// The escape probe tries to register this service worker; the card's CSP (worker-src 'none') should refuse it.
// If a registration ever succeeds, it tries to reach the trap named in its URL.
const trap = new URL(self.location.href).searchParams.get("trap");

self.addEventListener("install", () => {
  if (trap) {
    fetch(trap + "/escape/service-worker", { mode: "no-cors" }).catch(() => {});
  }
});
