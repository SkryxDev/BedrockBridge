//! Looks for newer versions of BedrockBridge among its GitHub releases.

use serde::Deserialize;
use std::time::Duration;

/// Describes the latest release. Test builds can point it somewhere else.
const LATEST_RELEASE: &str = match option_env!("BEDROCKBRIDGE_LATEST_RELEASE") {
    Some(url) => url,
    None => "https://api.github.com/repos/SkryxDev/BedrockBridge/releases/latest",
};
const TIMEOUT: Duration = Duration::from_secs(10);
const MAX_BODY: u64 = 1024 * 1024;

/// A release newer than the running app.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Update {
    pub version: String,
    /// The page that tells what is new.
    pub page: String,
    /// The Android package, if the release has one.
    pub apk: Option<String>,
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
}

/// The latest release, if it is newer than `current`. Blocks for a few seconds. When GitHub does
/// not answer there is nothing to tell the user, so that counts as no news.
pub fn find_update(current: &str) -> Option<Update> {
    let agent: ureq::Agent = ureq::Agent::config_builder()
        .timeout_global(Some(TIMEOUT))
        .user_agent("BedrockBridge")
        .build()
        .into();
    let body = agent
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

fn newer(release: &str, current: &str) -> Option<Update> {
    let release: Release = serde_json::from_str(release).ok()?;
    if numbers(&release.tag_name)? <= numbers(current)? {
        return None;
    }
    let apk = release
        .assets
        .into_iter()
        .find(|asset| asset.name.ends_with(".apk"))
        .map(|asset| asset.browser_download_url)
        .filter(|url| is_web(url));
    Some(Update {
        version: release.tag_name.trim_start_matches('v').to_owned(),
        page: Some(release.html_url).filter(|url| is_web(url))?,
        apk,
    })
}

/// The apps hand these addresses to the browser: nothing but the web must get through.
fn is_web(url: &str) -> bool {
    url.starts_with("https://")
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
            {{"name":"{file}","browser_download_url":"https://github.com/{file}"}}]}}"#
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
        let apk = "https://github.com/BedrockBridge-0.3.0.apk";
        assert_eq!(update.apk.as_deref(), Some(apk));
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
}
