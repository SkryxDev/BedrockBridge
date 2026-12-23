//! Forwards the technical log to the app, which shows it and lets people copy it.

use crate::BridgeListener;
use std::fmt::{self, Write};
use std::sync::{Arc, Mutex, Once, PoisonError};
use tracing::field::{Field, Visit};
use tracing::{Event, Subscriber};
use tracing_subscriber::layer::{Context, Layer, SubscriberExt};
use tracing_subscriber::util::SubscriberInitExt;
use tracing_subscriber::{EnvFilter, Registry};

static LISTENER: Mutex<Option<Arc<dyn BridgeListener>>> = Mutex::new(None);
static INSTALL: Once = Once::new();

pub(crate) fn forward_to(listener: Arc<dyn BridgeListener>) {
    *LISTENER.lock().unwrap_or_else(PoisonError::into_inner) = Some(listener);
    INSTALL.call_once(|| {
        let _ = Registry::default()
            .with(EnvFilter::new("warn,bridge_core=debug"))
            .with(Forward)
            .try_init();
    });
}

struct Forward;

impl<S: Subscriber> Layer<S> for Forward {
    fn on_event(&self, event: &Event<'_>, _: Context<'_, S>) {
        let mut line = Line::default();
        event.record(&mut line);
        let listener = LISTENER
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .clone();
        if let Some(listener) = listener {
            listener.on_log(format!("{}{}", line.message, line.fields));
        }
    }
}

#[derive(Default)]
struct Line {
    message: String,
    fields: String,
}

impl Visit for Line {
    fn record_debug(&mut self, field: &Field, value: &dyn fmt::Debug) {
        let _ = if field.name() == "message" {
            write!(self.message, "{value:?}")
        } else {
            write!(self.fields, " {}={value:?}", field.name())
        };
    }
}
