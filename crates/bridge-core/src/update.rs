//! Looks for newer versions of BedrockBridge among its GitHub releases, and downloads them.

use serde::Deserialize;
use sha2::{Digest, Sha256};
use std::fs::{self, File};
use std::io::{self, Read, Write};
use std::path::Path;
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};
use std::time::Duration;

/// Describes the latest release. Test builds can point it somewhere else.
const LATEST_RELEASE: &str = match option_env!("BEDROCKBRIDGE_LATEST_RELEASE") {
    Some(url) => url,
    None => "https://api.github.com/repos/SkryxDev/BedrockBridge/releases/latest",
};
/// Only a test build may do without HTTPS.
const TRIAL: bool = option_env!("BEDROCKBRIDGE_LATEST_RELEASE").is_some();
const TIMEOUT: Duration = Duration::from_secs(10);
const DOWNLOAD_TIMEOUT: Duration = Duration::from_secs(10 * 60);
const MAX_PACKAGE: u64 = 300 * 1024 * 1024;
const MAX_BODY: u64 = 1024 * 1024;

/// A release newer than the running app.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Update {
    pub version: String,
    /// The page that tells what is new.
    pub page: String,
    /// The Android package, if the release has one.
    pub apk: Option<Package>,
}

/// A file of a release.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Package {
    pub url: String,
    pub size: u64,
    /// Its SHA-256 in hexadecimal, if GitHub tells it.
    pub sha256: Option<String>,
}

#[derive(Debug, thiserror::Error)]
pub enum DownloadError {
    #[error("the download stopped: check the connection and try again")]
    Network,
    #[error("the downloaded file is not the one that was published: try again")]
    Damaged,
    #[error("the update can't be saved on this device: {0}")]
    Storage(io::Error),
    #[error("download cancelled")]
    Cancelled,
}

#[derive(Deserialize)]
struct Release {
    tag_name: String,
    html_url: String,
    #[serde(default)]
    assets: Vec<Asset>,
}

#[derive(Deserialize)]
struct Asset {
    name: String,
    browser_download_url: String,
    #[serde(default)]
    size: u64,
    digest: Option<String>,
}

/// The latest release, if it is newer than `current`. Blocks for a few seconds. When GitHub does
/// not answer there is nothing to tell the user, so that counts as no news.
pub fn find_update(current: &str) -> Option<Update> {
    let body = agent(TIMEOUT)
        .get(LATEST_RELEASE)
        .call()
        .and_then(|mut response| {
            let body = response.body_mut().with_config().limit(MAX_BODY);
            body.read_to_string()
        })
        .inspect_err(|error| tracing::debug!(%error, "no release to compare with"))
        .ok()?;
    newer(&body, current)
}

fn agent(timeout: Duration) -> ureq::Agent {
    ureq::Agent::config_builder()
        .timeout_connect(Some(TIMEOUT))
        .timeout_global(Some(timeout))
        .https_only(!TRIAL)
        .user_agent("BedrockBridge")
        .build()
        .into()
}

/// Downloads a package to `path`. Blocks until the end: `progress` receives the bytes so far, and by
/// answering `false` it cancels. The file only exists at the end, whole and checked.
pub fn download(
    package: &Package,
    path: &Path,
    progress: impl FnMut(u64) -> bool,
) -> Result<(), DownloadError> {
    let mut response = agent(DOWNLOAD_TIMEOUT)
        .get(&package.url)
        .call()
        .inspect_err(|error| tracing::debug!(%error, "no download"))
        .map_err(|_| DownloadError::Network)?;
    save(response.body_mut().as_reader(), package, path, progress)
}

fn save(
    mut body: impl Read,
    package: &Package,
    path: &Path,
    mut progress: impl FnMut(u64) -> bool,
) -> Result<(), DownloadError> {
    if let Some(folder) = path.parent() {
        fs::create_dir_all(folder).map_err(DownloadError::Storage)?;
    }
    // A download that was cancelled may still be waiting for the network: each has its own file.
    static COUNT: AtomicU32 = AtomicU32::new(0);
    let partial = path.with_extension(format!("{}.part", COUNT.fetch_add(1, Relaxed)));
    let result = (|| {
        let mut file = File::create(&partial).map_err(DownloadError::Storage)?;
        let mut hash = Sha256::new();
        let mut done = 0;
        let mut chunk = vec![0; 64 * 1024];
        loop {
            let length = match body.read(&mut chunk) {
                Ok(0) => break,
                Ok(length) => length,
                Err(error) if error.kind() == io::ErrorKind::Interrupted => continue,
                Err(_) => return Err(DownloadError::Network),
            };
            done += length as u64;
            if done > package.size.min(MAX_PACKAGE) {
                return Err(DownloadError::Damaged);
            }
            hash.update(&chunk[..length]);
            file.write_all(&chunk[..length])
                .map_err(DownloadError::Storage)?;
            if !progress(done) {
                return Err(DownloadError::Cancelled);
            }
        }
        if done < package.size {
            return Err(DownloadError::Network);
        }
        let sha256 = hex::encode(hash.finalize());
        if package.sha256.as_ref().is_some_and(|told| *told != sha256) {
            return Err(DownloadError::Damaged);
        }
        file.sync_all().map_err(DownloadError::Storage)?;
        fs::rename(&partial, path).map_err(DownloadError::Storage)
    })();
    if result.is_err() {
        let _ = fs::remove_file(&partial);
    }
    result
}

fn newer(release: &str, current: &str) -> Option<Update> {
    let release: Release = serde_json::from_str(release).ok()?;
    if numbers(&release.tag_name)? <= numbers(current)? {
        return None;
    }
    let apk = release
        .assets
        .into_iter()
        .find(|asset| asset.name.ends_with(".apk") && is_web(&asset.browser_download_url))
        .map(|asset| Package {
            url: asset.browser_download_url,
            size: asset.size,
            sha256: asset
                .digest
                .and_then(|digest| Some(digest.strip_prefix("sha256:")?.to_ascii_lowercase())),
        });
    Some(Update {
        version: release.tag_name.trim_start_matches('v').to_owned(),
        page: Some(release.html_url).filter(|url| is_web(url))?,
        apk,
    })
}

/// The apps open these addresses or install what is there: nothing but the web must get through.
fn is_web(url: &str) -> bool {
    url.starts_with("https://") || (TRIAL && url.starts_with("http://"))
}

/// `v0.2.1` as numbers, so that 0.10 comes after 0.9.
fn numbers(version: &str) -> Option<Vec<u32>> {
    let mut numbers = version
        .trim_start_matches('v')
        .split('.')
        .map(|part| part.parse().ok())
        .collect::<Option<Vec<u32>>>()?;
    while numbers.last() == Some(&0) {
        numbers.pop();
    }
    Some(numbers)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn release(tag: &str, file: &str) -> String {
        format!(
            r#"{{"tag_name":"{tag}","html_url":"https://github.com/x/releases/{tag}","draft":false,
            "assets":[{{"name":"notes.txt","browser_download_url":"https://github.com/notes"}},
            {{"name":"{file}","browser_download_url":"https://github.com/{file}","size":7,"digest":"sha256:AB12"}}]}}"#
        )
    }

    #[test]
    fn only_newer_versions_are_news() {
        for (tag, current, news) in [
            ("v0.3.0", "0.2.1", true),
            ("0.10.0", "0.9.9", true),
            ("v1.0", "0.9.9", true),
            ("v0.2.1", "0.2.1", false),
            ("v0.2", "0.2.0", false),
            ("v0.2.0", "0.2.1", false),
            ("nightly", "0.2.1", false),
        ] {
            let found = newer(&release(tag, "app.apk"), current);
            assert_eq!(found.is_some(), news, "{tag} over {current}");
        }
    }

    #[test]
    fn finds_the_android_package() {
        let update = newer(&release("v0.3.0", "BedrockBridge-0.3.0.apk"), "0.2.1").unwrap();
        assert_eq!(update.version, "0.3.0");
        assert_eq!(update.page, "https://github.com/x/releases/v0.3.0");
        let apk = update.apk.unwrap();
        assert_eq!(apk.url, "https://github.com/BedrockBridge-0.3.0.apk");
        assert_eq!((apk.size, apk.sha256.as_deref()), (7, Some("ab12")));
        assert_eq!(
            newer(&release("v1", "source.zip"), "0.2").unwrap().apk,
            None
        );
    }

    #[test]
    fn ignores_anything_that_is_not_a_release() {
        assert_eq!(newer(r#"{"message":"Not Found"}"#, "0.2.1"), None);
        assert_eq!(newer("<html>", "0.2.1"), None);
        let trap = release("v9", "app.apk").replace("https:", "file:");
        assert_eq!(newer(&trap, "0.2.1"), None);
    }

    #[test]
    fn keeps_only_a_whole_and_intact_file() {
        let folder = std::env::temp_dir().join(format!("bedrockbridge-{}", std::process::id()));
        let path = folder.join("app.apk");
        let content = vec![42; 200_000];
        let package = |size, sha256: Option<&str>| Package {
            url: String::new(),
            size,
            sha256: sha256.map(Into::into),
        };
        let right = hex::encode(Sha256::digest(&content));
        let mut seen = 0;
        let mut save_as = |package: Package, enough: u64| {
            save(&content[..], &package, &path, |done| {
                seen = done;
                done < enough
            })
        };

        let cut = save_as(package(300_000, None), u64::MAX);
        assert!(matches!(cut, Err(DownloadError::Network)));
        let longer = save_as(package(100_000, None), u64::MAX);
        assert!(matches!(longer, Err(DownloadError::Damaged)));
        let other = save_as(package(200_000, Some("ab12")), u64::MAX);
        assert!(matches!(other, Err(DownloadError::Damaged)));
        let stopped = save_as(package(200_000, Some(&right)), 1);
        assert!(matches!(stopped, Err(DownloadError::Cancelled)));
        assert_eq!(fs::read_dir(&folder).unwrap().count(), 0);

        save_as(package(200_000, Some(&right)), u64::MAX).unwrap();
        assert_eq!(seen, 200_000);
        assert_eq!(fs::read(&path).unwrap(), content);
        fs::remove_dir_all(folder).unwrap();
    }
}
