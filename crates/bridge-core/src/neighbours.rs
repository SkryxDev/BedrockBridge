//! I dispositivi che potrebbero trovarsi nella rete di casa.

use std::net::Ipv4Addr;

/// Le reti domestiche hanno di solito 254 posti. Oltre questo limite scrivere a tutti è scortese.
const MAX_HOSTS: u32 = 1024;

/// Tutti gli altri indirizzi delle reti private a cui è collegato questo dispositivo.
pub(crate) fn neighbours() -> Vec<Ipv4Addr> {
    let mut found: Vec<Ipv4Addr> = if_addrs::get_if_addrs()
        .unwrap_or_default()
        .into_iter()
        .filter(|interface| !interface.is_loopback() && !interface.is_p2p())
        .filter_map(|interface| match interface.addr {
            if_addrs::IfAddr::V4(address) => Some(network(address.ip, address.netmask)),
            if_addrs::IfAddr::V6(_) => None,
        })
        .flatten()
        .collect();
    found.sort_unstable();
    found.dedup();
    found
}

fn network(own: Ipv4Addr, mask: Ipv4Addr) -> Vec<Ipv4Addr> {
    let (own_bits, mask) = (u32::from(own), u32::from(mask));
    let size = (!mask).saturating_add(1);
    if !own.is_private() || !(4..=MAX_HOSTS).contains(&size) {
        return Vec::new();
    }
    let base = own_bits & mask;
    // Il primo indirizzo indica la rete, l'ultimo è il broadcast.
    (1..size - 1)
        .map(|host| Ipv4Addr::from(base + host))
        .filter(|address| *address != own)
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn elenca_la_rete_di_casa_senza_se_stesso() {
        let found = network([192, 168, 1, 75].into(), [255, 255, 255, 0].into());
        assert_eq!(found.len(), 253);
        assert_eq!(found[0], Ipv4Addr::new(192, 168, 1, 1));
        assert_eq!(found.last(), Some(&Ipv4Addr::new(192, 168, 1, 254)));
        assert!(!found.contains(&Ipv4Addr::new(192, 168, 1, 75)));
    }

    #[test]
    fn lascia_stare_reti_pubbliche_enormi_o_punto_a_punto() {
        let none: Vec<Ipv4Addr> = Vec::new();
        assert_eq!(network([10, 0, 0, 5].into(), [255, 0, 0, 0].into()), none);
        assert_eq!(
            network([8, 8, 8, 8].into(), [255, 255, 255, 0].into()),
            none
        );
        assert_eq!(
            network([10, 1, 1, 1].into(), [255, 255, 255, 255].into()),
            none
        );
    }
}
