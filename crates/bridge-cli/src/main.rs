//! BedrockBridge from the terminal: the same core as the apps, handy for testing and diagnosis.

use bridge_core::discovery::DISCOVERY_PORT;
use bridge_core::{Host, HostConfig, HostEvent, ServerAddress, ServerStatus, fetch_status};
use clap::{Parser, Subcommand};
use std::net::{IpAddr, SocketAddr};
use std::process::ExitCode;
use tracing_subscriber::EnvFilter;

#[derive(Parser)]
#[command(
    name = "bedrockbridge",
    version,
    about = "Your Bedrock server in the console's LAN list"
)]
struct Cli {
    /// Show the technical details
    #[arg(short, long, global = true)]
    verbose: bool,
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
    /// Announce one or more servers on the local network
    Start {
        /// Addresses, for example play.example.com:19132
        #[arg(required = true)]
        servers: Vec<ServerAddress>,
        /// Write directly to this console instead of waiting for it to search
        #[arg(long, value_name = "IP")]
        direct: Vec<IpAddr>,
        /// Announce to the whole home network, as the iPhone app does
        #[arg(long)]
        sweep: bool,
        /// Ignore the console's searches, as an iPhone without the permission would
        #[arg(long)]
        ignore_requests: bool,
    },
    /// Check whether a server is reachable and ready for consoles
    Check { server: ServerAddress },
}

#[tokio::main]
async fn main() -> ExitCode {
    let cli = Cli::parse();
    let filter = if cli.verbose {
        "warn,bridge_core=debug"
    } else {
        "warn"
    };
    tracing_subscriber::fmt()
        .with_env_filter(EnvFilter::new(filter))
        .with_writer(std::io::stderr)
        .init();

    let result = match cli.command {
        Command::Check { server } => check(&server).await,
        Command::Start {
            servers,
            direct,
            sweep,
            ignore_requests,
        } => {
            let mut config = HostConfig::new(servers);
            config.direct = direct
                .into_iter()
                .map(|ip| SocketAddr::new(ip, DISCOVERY_PORT))
                .collect();
            config.sweep = sweep;
            config.ignore_requests = ignore_requests;
            start(config).await
        }
    };
    match result {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("Error: {error}");
            ExitCode::FAILURE
        }
    }
}

async fn check(server: &ServerAddress) -> Result<(), Box<dyn std::error::Error>> {
    println!("{server}: {}", describe(&fetch_status(server).await?));
    Ok(())
}

async fn start(config: HostConfig) -> Result<(), Box<dyn std::error::Error>> {
    let (_host, mut events) = Host::start(config).await?;
    println!("Listening. On the console, open the list of LAN games. Ctrl+C to stop.");
    loop {
        tokio::select! {
            Some(event) = events.recv() => println!("{}", line(&event)),
            _ = tokio::signal::ctrl_c() => return Ok(()),
        }
    }
}

fn describe(status: &ServerStatus) -> String {
    let https = if status.secure {
        "HTTPS yes"
    } else {
        "HTTPS no, the console may refuse it"
    };
    format!(
        "“{}”, version {}, {}/{} players, {https}",
        status.name, status.version, status.players, status.max_players
    )
}

fn line(event: &HostEvent) -> String {
    match event {
        HostEvent::ServerOnline { server, status } => format!("{server}: {}", describe(status)),
        HostEvent::ServerOffline { server, reason } => format!("{server}: {reason}"),
        HostEvent::ConsoleFound { address } => format!("Console found: {address}"),
        HostEvent::Joining { server, console } => format!("{console} is joining {server}"),
        HostEvent::Transferred { server, console } => format!("{console} transferred to {server}"),
        HostEvent::JoinFailed {
            server,
            console,
            reason,
        } => format!("{console} did not get into {server}: {reason}"),
        HostEvent::LocalNetworkBlocked => "The system is blocking the local network".into(),
    }
}
