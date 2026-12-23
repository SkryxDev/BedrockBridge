//! BedrockBridge da terminale: stesso core delle app, utile per provare e diagnosticare.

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
    about = "Il tuo server Bedrock nella lista LAN della console"
)]
struct Cli {
    /// Mostra i dettagli tecnici
    #[arg(short, long, global = true)]
    verbose: bool,
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
    /// Annuncia uno o più server sulla rete locale
    Start {
        /// Indirizzi, per esempio play.esempio.it:19132
        #[arg(required = true)]
        servers: Vec<ServerAddress>,
        /// Scrive direttamente a questa console invece di aspettare che cerchi
        #[arg(long, value_name = "IP")]
        direct: Vec<IpAddr>,
        /// Si annuncia a tutta la rete di casa, come fa l'app per iPhone
        #[arg(long)]
        sweep: bool,
        /// Ignora le ricerche della console, come farebbe un iPhone senza permesso
        #[arg(long)]
        ignore_requests: bool,
    },
    /// Controlla se un server è raggiungibile e pronto per le console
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
            eprintln!("Errore: {error}");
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
    println!("In ascolto. Sulla console apri la lista delle partite LAN. Ctrl+C per fermare.");
    loop {
        tokio::select! {
            Some(event) = events.recv() => println!("{}", line(&event)),
            _ = tokio::signal::ctrl_c() => return Ok(()),
        }
    }
}

fn describe(status: &ServerStatus) -> String {
    let https = if status.secure {
        "HTTPS sì"
    } else {
        "HTTPS no, Xbox 26.70 può rifiutarlo"
    };
    format!(
        "«{}», versione {}, {}/{} giocatori, {https}",
        status.name, status.version, status.players, status.max_players
    )
}

fn line(event: &HostEvent) -> String {
    match event {
        HostEvent::ServerOnline { server, status } => format!("{server}: {}", describe(status)),
        HostEvent::ServerOffline { server, reason } => format!("{server}: {reason}"),
        HostEvent::ConsoleFound { address } => format!("Console trovata: {address}"),
        HostEvent::Joining { server, console } => format!("{console} sta entrando in {server}"),
        HostEvent::Transferred { server, console } => format!("{console} trasferita a {server}"),
        HostEvent::JoinFailed {
            server,
            console,
            reason,
        } => format!("{console} non è entrata in {server}: {reason}"),
        HostEvent::LocalNetworkBlocked => "Il sistema blocca la rete locale".into(),
    }
}
