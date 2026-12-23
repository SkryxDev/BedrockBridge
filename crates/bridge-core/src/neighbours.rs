//! The devices that may be on the home network.

use std::net::Ipv4Addr;

/// Home networks usually have 254 seats. Beyond this limit, writing to everyone is rude.
const MAX_HOSTS: u32 = 1024;

/// Every other address on the private networks this device is connected to.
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
    // The first address names the network, the last one is the broadcast.
    (1..size - 1)
        .map(|host| Ipv4Addr::from(base + host))
        .filter(|address| *address != own)
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lists_the_home_network_without_itself() {
        let found = network([192, 168, 1, 75].into(), [255, 255, 255, 0].into());
        assert_eq!(found.len(), 253);
        assert_eq!(found[0], Ipv4Addr::new(192, 168, 1, 1));
        assert_eq!(found.last(), Some(&Ipv4Addr::new(192, 168, 1, 254)));
        assert!(!found.contains(&Ipv4Addr::new(192, 168, 1, 75)));
    }

    #[test]
    fn leaves_public_huge_and_point_to_point_networks_alone() {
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
