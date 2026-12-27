use std::collections::BTreeMap;
use std::sync::atomic::{AtomicU64, Ordering::Relaxed};
use std::sync::Mutex;

pub static UP: AtomicU64 = AtomicU64::new(0);
pub static DOWN: AtomicU64 = AtomicU64::new(0);
pub static ACTIVE: AtomicU64 = AtomicU64::new(0);
pub static TOTAL: AtomicU64 = AtomicU64::new(0);
pub static WS: AtomicU64 = AtomicU64::new(0);
pub static CF: AtomicU64 = AtomicU64::new(0);
pub static TCP: AtomicU64 = AtomicU64::new(0);
pub static ERRORS: AtomicU64 = AtomicU64::new(0);
pub static MASKED: AtomicU64 = AtomicU64::new(0);
pub static BAD: AtomicU64 = AtomicU64::new(0);
pub static POOL_HITS: AtomicU64 = AtomicU64::new(0);
pub static POOL_MISSES: AtomicU64 = AtomicU64::new(0);

pub fn inc(c: &AtomicU64) {
    c.fetch_add(1, Relaxed);
}

pub fn add(c: &AtomicU64, n: u64) {
    c.fetch_add(n, Relaxed);
}

pub fn sub1(c: &AtomicU64) {
    // a plain loop: `fetch_update` is deprecated on new compilers and its replacement is missing on older ones
    let mut v = c.load(Relaxed);
    while v > 0 {
        match c.compare_exchange_weak(v, v - 1, Relaxed, Relaxed) {
            Ok(_) => break,
            Err(now) => v = now,
        }
    }
}

// ---- routes: which upstream method client sessions use ------------------------------------

/// Upstream method of a client session. The JSON names are part of the Kotlin-facing schema.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Route {
    /// Direct WebSocket to Telegram (pool).
    Ws,
    /// Cloudflare Worker.
    Worker,
    /// Cloudflare-proxied WebSocket.
    Cf,
    /// Plain TCP to the DC.
    Tcp,
    /// HTTP/2 media lane through Cloudflare.
    H2,
}

impl Route {
    pub const ALL: [Route; 5] = [Route::Ws, Route::Worker, Route::Cf, Route::Tcp, Route::H2];

    pub fn name(self) -> &'static str {
        match self {
            Route::Ws => "ws",
            Route::Worker => "worker",
            Route::Cf => "cf",
            Route::Tcp => "tcp",
            Route::H2 => "h2",
        }
    }
}

static ROUTES_ACTIVE: [AtomicU64; 5] = [const { AtomicU64::new(0) }; 5];
static ROUTES_TOTAL: [AtomicU64; 5] = [const { AtomicU64::new(0) }; 5];
/// dc -> (last successfully used route, its connect time in ms or -1).
static DC_ROUTES: Mutex<BTreeMap<u32, (Route, i64)>> = Mutex::new(BTreeMap::new());

/// Counts one live session on a route; the active counter drops again when this is dropped
/// (early return, panic unwinding or the task being aborted).
pub struct RouteGuard(Route);

impl RouteGuard {
    pub fn new(r: Route) -> Self {
        inc(&ROUTES_TOTAL[r as usize]);
        inc(&ROUTES_ACTIVE[r as usize]);
        RouteGuard(r)
    }
}

impl Drop for RouteGuard {
    fn drop(&mut self) {
        sub1(&ROUTES_ACTIVE[self.0 as usize]);
    }
}

/// Remembers the route that last worked for `dc` (`ms` = connect time, -1 if unknown).
pub fn note_dc_route(dc: u32, r: Route, ms: i64) {
    DC_ROUTES.lock().unwrap_or_else(|p| p.into_inner()).insert(dc, (r, ms));
}

pub fn route_active(r: Route) -> u64 {
    ROUTES_ACTIVE[r as usize].load(Relaxed)
}

pub fn route_total(r: Route) -> u64 {
    ROUTES_TOTAL[r as usize].load(Relaxed)
}

fn routes_obj(f: impl Fn(Route) -> u64) -> String {
    let items: Vec<String> = Route::ALL.iter().map(|r| format!("\"{}\":{}", r.name(), f(*r))).collect();
    format!("{{{}}}", items.join(","))
}

/// Short text for logs, e.g. "ws=3 cf=1" (routes with no live session are left out).
pub fn active_routes_line() -> String {
    let v: Vec<String> = Route::ALL
        .iter()
        .filter(|r| route_active(**r) > 0)
        .map(|r| format!("{}={}", r.name(), route_active(*r)))
        .collect();
    if v.is_empty() { "none".into() } else { v.join(" ") }
}

pub fn reset() {
    for c in ROUTES_TOTAL.iter() {
        c.store(0, Relaxed);
    }
    DC_ROUTES.lock().unwrap_or_else(|p| p.into_inner()).clear();
    for c in [&UP, &DOWN, &ACTIVE, &TOTAL, &WS, &CF, &TCP, &ERRORS, &BAD, &MASKED, &POOL_HITS, &POOL_MISSES] {
        c.store(0, Relaxed);
    }
}

/// The keys the Python core reports, plus routes and the pool's ready / target socket counts.
pub fn json() -> String {
    let h = POOL_HITS.load(Relaxed);
    let m = POOL_MISSES.load(Relaxed);
    let (ready, target) = crate::proxy::pool_counts();
    let dc_routes: Vec<String> = DC_ROUTES
        .lock()
        .unwrap_or_else(|p| p.into_inner())
        .iter()
        .map(|(dc, (r, ms))| format!("\"{dc}\":{{\"method\":\"{}\",\"ms\":{ms}}}", r.name()))
        .collect();
    format!(
        "{{\"up\":{},\"down\":{},\"active\":{},\"total\":{},\"ws\":{},\"cf\":{},\"tcp\":{},\"errors\":{},\"pool_hits\":{},\"pool_total\":{},\"pool_ready\":{ready},\"pool_target\":{target},\"routes_active\":{},\"routes_total\":{},\"dc_routes\":{{{}}}}}",
        UP.load(Relaxed), DOWN.load(Relaxed), ACTIVE.load(Relaxed), TOTAL.load(Relaxed),
        WS.load(Relaxed), CF.load(Relaxed), TCP.load(Relaxed), ERRORS.load(Relaxed), h, h + m,
        routes_obj(route_active), routes_obj(route_total), dc_routes.join(",")
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn guard_balances_even_on_panic_and_early_drop() {
        let (a0, t0) = (route_active(Route::H2), route_total(Route::H2));
        {
            let _g1 = RouteGuard::new(Route::H2);
            let _g2 = RouteGuard::new(Route::H2);
            assert_eq!(route_active(Route::H2), a0 + 2);
        }
        assert_eq!(route_active(Route::H2), a0);
        assert_eq!(route_total(Route::H2), t0 + 2);
        let r = std::panic::catch_unwind(|| {
            let _g = RouteGuard::new(Route::H2);
            panic!("boom");
        });
        assert!(r.is_err());
        assert_eq!(route_active(Route::H2), a0, "guard must release during unwinding");
        assert_eq!(route_total(Route::H2), t0 + 3);
    }

    /// Every key the Android app reads must be in the stats JSON with the right type. The list
    /// mirrors android/app/src/main/java/org/flowseal/tgwsproxy/CoreStats.kt (the only parser):
    /// a missing key would silently read as 0 there, so keep the two in step.
    #[test]
    fn keys_read_by_the_app() {
        note_dc_route(4244, Route::Ws, 7);
        let v: serde_json::Value = serde_json::from_str(&json()).expect("stats must be valid JSON");
        for k in ["up", "down", "errors", "pool_hits", "pool_total", "pool_ready", "pool_target"] {
            assert!(v[k].is_u64(), "{k}");
        }
        for r in ["ws", "worker", "cf", "tcp", "h2"] {
            assert!(v["routes_active"][r].is_u64(), "routes_active.{r}");
        }
        assert!(v["dc_routes"]["4244"]["method"].is_string(), "dc_routes.<dc>.method");
        assert!(v["dc_routes"]["4244"]["ms"].is_i64(), "dc_routes.<dc>.ms");
    }

    #[test]
    fn json_shape() {
        let _g = RouteGuard::new(Route::Worker);
        note_dc_route(4242, Route::Cf, 123);
        note_dc_route(4243, Route::Tcp, -1);
        let v: serde_json::Value = serde_json::from_str(&json()).expect("stats must be valid JSON");
        for k in ["up", "down", "active", "total", "ws", "cf", "tcp", "errors", "pool_hits", "pool_total", "pool_ready", "pool_target"] {
            assert!(v[k].is_u64(), "existing key {k} missing");
        }
        for obj in ["routes_active", "routes_total"] {
            for r in ["ws", "worker", "cf", "tcp", "h2"] {
                assert!(v[obj][r].is_u64(), "{obj}.{r}");
            }
            assert_eq!(v[obj].as_object().unwrap().len(), 5);
        }
        assert!(v["routes_active"]["worker"].as_u64().unwrap() >= 1);
        assert_eq!(v["dc_routes"]["4242"]["method"], "cf");
        assert_eq!(v["dc_routes"]["4242"]["ms"], 123);
        assert_eq!(v["dc_routes"]["4243"]["method"], "tcp");
        assert_eq!(v["dc_routes"]["4243"]["ms"], -1);
    }
}
