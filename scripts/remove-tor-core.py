#!/usr/bin/env python3
"""Fail-closed Tor removal for the pinned Shroudly C engine. (staging pass 2)

This script edits source only. It never invokes Gradle, NDK, CMake, Make,
or an APK task. Every transformation is bounded by upstream markers; an
unexpected upstream drift aborts before any files are written.
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
FILES = {
    "appof_h": ROOT / "core/src/appof.h",
    "appof_c": ROOT / "core/src/appof.c",
    "conns_h": ROOT / "core/src/conns.h",
    "conns_c": ROOT / "core/src/conns.c",
    "engine_h": ROOT / "core/src/engine.h",
    "engine_c": ROOT / "core/src/engine.c",
    "main_c": ROOT / "core/src/main.c",
    "embedded_test": ROOT / "core/test/test_embedded.c",
}
original = {k: p.read_text(encoding="utf-8") for k, p in FILES.items()}
updated = dict(original)


def replace_once(text: str, old: str, new: str, label: str) -> str:
    n = text.count(old)
    if n != 1:
        raise RuntimeError(f"{label}: expected one exact match, found {n}")
    return text.replace(old, new, 1)


def remove_between(text: str, start: str, end: str, label: str) -> str:
    a = text.find(start)
    if a < 0:
        raise RuntimeError(f"{label}: start marker missing")
    if text.find(start, a + len(start)) >= 0:
        raise RuntimeError(f"{label}: start marker is not unique")
    b = text.find(end, a + len(start))
    if b < 0:
        raise RuntimeError(f"{label}: end marker missing")
    return text[:a] + text[b:]


def remove_line(text: str, line: str, label: str) -> str:
    return replace_once(text, line + "\n", "", label)

def replace_between(text: str, start: str, end: str, replacement: str, label: str) -> str:
    a = text.find(start)
    if a < 0:
        raise RuntimeError(f"{label}: start marker missing")
    if text.find(start, a + len(start)) >= 0:
        raise RuntimeError(f"{label}: start marker is not unique")
    b = text.find(end, a + len(start))
    if b < 0:
        raise RuntimeError(f"{label}: end marker missing")
    return text[:a] + replacement + text[b:]


# appof: retain process/UID attribution and APPS reporting, remove only the
# per-app Tor allowlist and its generation counter. Earlier commits may already
# have completed this part; accept the clean state only after strict checks.
s = updated["appof_c"]
if "static atomic_int g_ready, g_npick;" in s:
    s = replace_once(s, "static atomic_int g_ready, g_npick;", "static atomic_int g_ready;", "appof pick counter")
    s = remove_line(s, "static atomic_uint g_gen;", "appof generation counter")
    s = remove_line(s, "static char g_pick[APPOF_MAX][APPOF_KEY];", "appof picked-app table")
    s = remove_between(s, "static int picked(const char *key)", "void appof_set_lookup", "appof Tor selection API")
    s = remove_between(s, "int appof_tor(const app_flow *f)", "void appof_whose", "appof Tor flow test")
    s = s.replace("  atomic_store(&g_npick, 0);\\n  atomic_fetch_add(&g_gen, 1);\\n", "", 1)
    s = replace_once(
        s,
        'engine_printf("{\\\"type\\\":\\\"app\\\",\\\"key\\\":\\\"%s\\\",\\\"name\\\":\\\"%s\\\",\\\"open\\\":%d,\\\"tor\\\":%d}\\n", k, nm, g_seen[i].open, picked(g_seen[i].key) >= 0);',
        'engine_printf("{\\\"type\\\":\\\"app\\\",\\\"key\\\":\\\"%s\\\",\\\"name\\\":\\\"%s\\\",\\\"open\\\":%d}\\n", k, nm, g_seen[i].open);',
        "appof APPS JSON",
    )
elif re.search(r"\\b(?:appof_tor|g_npick|g_pick|g_gen|picked)\\b|\\\"tor\\\"\\s*:", s, re.I):
    raise RuntimeError("appof.c: neither recognized pre-cleanup nor verified clean state")
updated["appof_c"] = s

s = updated["appof_h"]
if "appof_tor_add" in s or "appof_tor(" in s:
    s = re.sub(r"(?m)^int\\s+appof_tor_add\\(.*?;\\nint\\s+appof_tor_del\\(.*?;\\nvoid appof_tor_clear\\(.*?;\\nint\\s+appof_tor_any\\(.*?;\\n/\\* Moves with every change: what was found before it is asked again\\. \\*/\\nunsigned appof_gen\\(.*?;\\n/\\* 1 if f is a connection of a program picked\\. \\*/\\nint\\s+appof_tor\\(.*?;\\n", "", s, count=1, flags=re.S)
    s = remove_between(s, "/*\\n * Which program a connection came from,", "#ifndef SHROUDLY_APPOF_H", "appof.h obsolete feature documentation")
    s = "/*\\n * Identifying the program that opened a connection. On desktop systems\\n * the engine consults the operating system's socket/process table. On phones\\n * the VPN tunnel supplies a compact note containing protocol, address family,\\n * ports and endpoint addresses; appof_set_lookup resolves the owning app.\\n *\\n * The identity is used by APPS reporting and by connection attribution. The\\n * tunnel note is not an authorization mechanism: it identifies the socket\\n * owner, while routing policy is handled independently.\\n */\\n" + s
elif re.search(r"appof_tor|APP-TOR", s, re.I):
    raise RuntimeError("appof.h: unexpected Tor API remains")
updated["appof_h"] = s

# conns: preserve BLOCK, ONLY, app attribution, connection accounting and
# family handling; remove Tor host/IP lists and the Tor route field.
s = updated["conns_c"]
s = remove_between(
    s,
    "/* Names the user sends through Tor",
    "static char g_only[CONNS_BLOCK][256];",
    "conns Tor list globals",
)
s = remove_between(
    s,
    "/* An address, as bytes:",
    "/* A service is listed whole:",
    "conns Tor address/range functions",
)
s = replace_once(
    s,
    'return r == CONN_TECHNIQUE ? "technique" : r == CONN_SERVER ? "server" : r == CONN_TOR ? "tor" : r == CONN_UDP ? "udp" : "direct";',
    'return r == CONN_TECHNIQUE ? "technique" : r == CONN_SERVER ? "server" : r == CONN_UDP ? "udp" : "direct";',
    "connection route names",
)
s = remove_line(s, '    int tor = list_has(g_tor, g_ntor, r->host) || ranges_have(r->host);', "conns Tor JSON field")
s = replace_once(
    s,
    '                  "\\"route\\":\\"%s\\",\\"blocked\\":%d,\\"refused\\":%llu,\\"ago\\":%llu,\\"tor\\":%d}\\n",',
    '                  "\\"route\\":\\"%s\\",\\"blocked\\":%d,\\"refused\\":%llu,\\"ago\\":%llu}\\n",',
    "conns JSON format",
)
s = replace_once(
    s,
    '                  (unsigned long long)r->blocked, (unsigned long long)(now > idx[k].last ? now - idx[k].last : 0), tor);',
    '                  (unsigned long long)r->blocked, (unsigned long long)(now > idx[k].last ? now - idx[k].last : 0));',
    "conns JSON arguments",
)
updated["conns_c"] = s

s = updated["conns_h"]
s = replace_once(
    s,
    "enum { CONN_DIRECT = 0, CONN_TECHNIQUE = 1, CONN_SERVER = 2, CONN_TOR = 3, CONN_UDP = 4 };",
    "enum { CONN_DIRECT = 0, CONN_TECHNIQUE = 1, CONN_SERVER = 2, CONN_UDP = 3 };",
    "conns route enum",
)
s = remove_between(
    s,
    "/* 1 if the user sends this name (or one above it) through Tor. */",
    "/* Only listed names worked on: 1 if this one is left as it is. */",
    "conns Tor public API",
)
s = re.sub(r"(?s)/\*.*?through Tor.*?\*/\s*", "", s, count=1)
updated["conns_h"] = s

# engine public configuration: keep the user's own upstream proxy intact.
s = updated["engine_h"]
s = remove_between(
    s,
    "  /* --fallback-file:",
    "  /* --fake-net:",
    "engine fallback config fields",
)
s = remove_line(s, "  _Atomic uint64_t fallback;      /* connections the last way out carried */", "engine fallback stats")
s = remove_line(s, "int  engine_load_fallback(engine_config *cfg, const char *path);", "engine fallback loader declaration")
s = remove_between(
    s,
    "/* The names the last way out carried, forgotten",
    "void engine_stop(void);",
    "engine fallback lifecycle declarations",
)
updated["engine_h"] = s

# main: remove fallback option/config and Tor-only control commands. Keep
# DNS/system fallback, user upstream, BLOCK/ONLY, APPS and APP-SELF.
s = updated["main_c"]
s = remove_line(s, 'static char g_fallback_file[1024] = "";', "main fallback path")
s = replace_once(
    s,
    '    "  --fallback-file <path> the last way out (Tor on this device, say), the same line:\\n"\n    "                        only for a connection nothing else got through\\n"\n',
    "",
    "main fallback help",
)
s = remove_line(s, '    else if (!strcmp(argv[i], "--fallback-file") && i+1<argc) strncpy(g_fallback_file, argv[++i], sizeof(g_fallback_file)-1);', "main fallback argument")
s = remove_between(
    s,
    "  /* The last way out: unusable, it is only left out",
    "\n#if defined(SHROUDLY_RAW)",
    "main fallback config loading",
)
s = remove_between(
    s,
    "    /* Something better than the last way out is there now",
    '    else if (!strcmp(line, "BLOCK-CLEAR"))',
    "main fallback forget command",
)
for line in (
    '    else if (!strcmp(line, "TOR-CLEAR")) conns_tor_clear(engine_fallback_drop);',
    '    else if (!strncmp(line, "TOR ", 4)) {',
    '      int ended = conns_tor_add(line + 4);',
    '      if (ended >= 0) engine_printf("{\\"type\\":\\"tor_site\\",\\"ok\\":1,\\"ended\\":%d}\\n", ended);',
    "    }",
    '    else if (!strncmp(line, "UNTOR ", 6)) { conns_tor_del(line + 6); engine_fallback_drop(line + 6); }',
    '    else if (!strcmp(line, "APP-TOR-CLEAR")) appof_tor_clear();',
    '    else if (!strncmp(line, "APP-TOR ", 8)) {',
    '      if (appof_tor_add(line + 8) >= 0) engine_printf("{\\"type\\":\\"app_tor\\",\\"ok\\":1,\\"ended\\":%d}\\n", conns_app_end(line + 8));',
    "    }",
    '    else if (!strncmp(line, "APP-UNTOR ", 10)) { if (appof_tor_del(line + 10) == 1) conns_app_end(line + 10); }',
):
    # The standalone closing brace is shared with other branches; remove only
    # the exact Tor branch block via its full surrounding source below.
    if line == "    }":
        continue
    s = s.replace(line + "\n", "")
s = remove_between(
    s,
    '    else if (!strncmp(line, "TOR ", 4)) {',
    '    else if (!strcmp(line, "ONLY-CLEAR"))',
    "main Tor control branches",
) if '    else if (!strncmp(line, "TOR ", 4)) {' in s else s
s = replace_once(
    s,
    '    else if (!strcmp(line, "ONLY-CLEAR")) conns_only_clear();',
    '    else if (!strcmp(line, "APPS")) conns_apps_emit();\n    else if (!strncmp(line, "APP-SELF ", 9)) appof_self(atol(line + 9));\n    else if (!strcmp(line, "ONLY-CLEAR")) conns_only_clear();',
    "restore non-Tor app commands",
) if '    else if (!strcmp(line, "APPS")) conns_apps_emit();' not in s else s
# Remove only now-orphaned explanatory comment if present.
s = re.sub(r'(?m)^\s*/\* A program sent through Tor whole, or no longer \(appof\.h\)\. \*/\n', "", s)
updated["main_c"] = s

# Engine: remove Tor-only state machine/fallback paths, retaining the
# regular DPI ladder, learned strategies, DNS alternative resolver fallback,
# UDP relay and user-configured own-server path.
s = updated["engine_c"]
s = remove_line(s, "#define BURST_SITE         12   /* a name whose site the last way out carries: two batches */", "engine fallback batch size")
s = remove_line(s, "#define RACE_FB_MS  3000", "engine fallback race constant")

# The top fallback/cuts tables sit immediately before the independent cool
# table cleanup helper; keep cool_drop() verbatim.
s = remove_between(
    s,
    "/* ── names the last way out carries",
    "/* Something answered for the host. */",
    "engine fallback memory and cut counters",
)

# Remove the obsolete fallback configuration loader (the own-server
# engine_load_upstream implementation remains in place).
s = remove_between(
    s,
    "/* --fallback-file: the same line, for the last way out. */",
    "/* ── stand-in addresses (--fake-net)",
    "engine fallback configuration loader",
)

# Remove generic fallback proxy configuration/reporting while preserving the
# normal upstream proxy and its SOCKS/HTTP implementation.
s = remove_between(
    s,
    "static proxy_ref fallback_ref(void)",
    "static void proxy_report(",
    "engine fallback proxy reference",
)
s = replace_once(
    s,
    "  int fallback;\n} proxy_ref;",
    "} proxy_ref;",
    "proxy_ref fallback flag",
)
s = replace_once(
    s,
    "proxy_ref r = { g_cfg.upstream_kind, g_cfg.upstream_host, g_cfg.upstream_port, g_cfg.upstream_user, g_cfg.upstream_pass, 0 };",
    "proxy_ref r = { g_cfg.upstream_kind, g_cfg.upstream_host, g_cfg.upstream_port, g_cfg.upstream_user, g_cfg.upstream_pass };",
    "upstream proxy initializer",
)
s = replace_between(
    s,
    "static void proxy_report(",
    "/* Set by proxy_open once the server greeted us",
    """static void proxy_report(const proxy_ref *x, const char *why, const char *host) {
  static atomic_uint_fast64_t last = 0;
  uint64_t t = now_ms(), prev = atomic_load(&last);
  if (prev && t - prev < 30000) return;
  atomic_store(&last, t);
  (void)x; (void)host;
  engine_printf("{\\"type\\":\\"upstream\\",\\"ok\\":0,\\"why\\":\\"%s\\"}\\n", why);
}

""",    "upstream-only proxy reporter",
)
# Remove fallback-only per-thread status while retaining proxy error reporting.
s = remove_between(
    s,
    "/* Set by proxy_open once the server greeted us",
    "/* SOCKS5's greeting on s,",
    "proxy fallback thread-local state",
)
s = replace_once(s, "  t_proxy_greeted = 1;\n", "", "proxy greeting Tor flag")
s = replace_once(s, "    if (b[1] != 0) { t_proxy_said = 1; sock_close(s); return SOCK_INVALID; }", "    if (b[1] != 0) { sock_close(s); return SOCK_INVALID; }", "proxy site rejection Tor flag")
s = replace_once(s, "    if (code != 200) { t_proxy_said = 1; sock_close(s); return SOCK_INVALID; }", "    if (code != 200) { sock_close(s); return SOCK_INVALID; }", "HTTP proxy rejection Tor flag")
s = replace_once(s, "  int wait_ms = x->fallback ? 45000 : 15000;", "  int wait_ms = 15000;", "upstream connect timeout")
proxy_start = s.find("static sock_t proxy_open(")
proxy_end = s.find("/* ── datagrams through the user's own server", proxy_start)
if proxy_start < 0 or proxy_end < 0:
    raise RuntimeError("proxy_open boundary missing")
proxy_chunk = s[proxy_start:proxy_end]
proxy_chunk = replace_once(
    proxy_chunk,
    "  uint64_t t0 = now_ms();\n",
    "",
    "proxy_open timing local",
)
s = s[:proxy_start] + proxy_chunk + s[proxy_end:]

s = replace_between(
    s,
    "  /* Tor through bridges takes longer to reach a site",
    "  int wait_ms = 15000;",
    "  /* The configured upstream proxy has a bounded response time. */\n",
    "proxy timeout documentation",
)
s = replace_once(s, "  if (x->fallback) atomic_store(&g_fb_ok_at, now_ms());\n", "", "fallback proxy health")
s = replace_once(s, "  if (greeted && age_ms(now_ms(), t0) + 2000 < (uint64_t)wait_ms) t_proxy_gone = 1;", "", "proxy fallback disconnect status")
s = replace_once(
    s,
    "  /* Broken off well before its time is up: the server went away (t_proxy_gone). */\n",
    "",
    "proxy Tor failure comment",
) if "  /* Broken off well before its time is up: the server went away (t_proxy_gone). */\n" in s else s

# Replace fallback wording in generic upstream proxy and DPI ladder comments.
s = replace_between(
    s,
    "/* A server to go through: the user's own (--upstream-file)",
    "typedef struct {",
    "/* The proxy configured by the user in --upstream-file. */\n",
    "upstream proxy documentation",
)
s = replace_once(
    s,
    "  uint32_t tried = 0;   /* techniques this connection's ladder tried, for bg_search */",
    "  uint32_t tried = 0;   /* techniques this connection's ladder tried */",
    "DPI ladder tried comment",
)
s = remove_between(
    s,
    "      /* Another name of a site the last way out carries:",
    "      uint64_t ladder_t0 = now_ms();",
    "site-short fallback comment",
)
s = remove_between(
    s,
    "/* The same wait where the last way out (--fallback-file) is there and has",
    "/* How many re-dialled connections all ladders together may hold open at once.",
    "fallback race documentation",
)

s = replace_between(
    s,
    "  /* It spoke SOCKS, then gave no answer to the site in time (or broke off):",
    "  proxy_report(x,",
    "  /* The configured upstream did not respond within its timeout. */\\n",
    "upstream timeout comment",
)

# Remove per-app Tor UDP handling; keep ordinary UDP and own-upstream QUIC policy.
s = remove_between(
    s,
    "/* 1 while the program behind it is one the user sends through Tor.",
    "static void udp_from_client(",
    "UDP app-to-Tor routing helper",
)
s = remove_between(
    s,
    "  /* A program the user sends through Tor (appof.h), which carries no",
    "  /* Through the user's own server (udp_up_ready)",
    "UDP app-to-Tor state",
)
s = replace_once(
    s,
    "if (d.port == 443 && (g_cfg.drop_quic || g_cfg.upstream_kind || udp_app_tor(u)))",
    "if (d.port == 443 && (g_cfg.drop_quic || g_cfg.upstream_kind))",
    "UDP QUIC Tor policy",
)
s = replace_once(
    s,
    "    } else if (d.port == 443 && plen >= 5 && (payload[0] & 0xc0) == 0xc0) u->quic_seen = 1;\n",
    "    }\n",
    "UDP QUIC Tor observation",
)

# Remove fallback-only C engine blocks and the fallback-only raw callback.
s = remove_line(s, "static void raw_to_fallback(const char *k);", "raw fallback declaration")
s = remove_line(s, "    raw_to_fallback(k);", "raw fallback call")
s = remove_between(
    s,
    "/* ── the search goes on behind the last way out",
    "/* ── the last way out (--fallback-file)",
    "engine background fallback search",
)
s = remove_between(
    s,
    "/* ── the last way out (--fallback-file)",
    "/* ── plain http:// requests on one server connection",
    "engine fallback routing and miss-state implementation",
)
s = remove_between(
    s,
    "/* The same for the last way out:",
    "static void via_upstream(",
    "fallback public-target policy",
) if "/* The same for the last way out:" in s else s

# Remove early per-app and per-domain Tor routing. The user's own upstream
# path immediately above these branches is intentionally retained.
s = replace_between(
    s,
    "  /* A program the user sends through Tor, all of it. */",
    "  if (rq.blockpage) {",
    "  /* Only listed names are worked on, and this is not one: out as it is. */\\n"
    "  if (!rq.blockpage && conns_only_skip(rq.host)) { via_plain(client, &rq); goto done; }\\n\\n"
    "  /* The user's own server carries it (see via_upstream). */\\n"
    "  if (g_cfg.upstream_kind && upstream_carries(rq.host)) { via_upstream(client, &rq, first); goto done; }\\n\\n",
    "early Tor app/site routing",
)
s = replace_once(
    s,
    "      if (app_via_tor(client, &tr) == 0) goto done;\n",
    "",
    "blockpage Tor app routing",
)
# Remove the late retry through the removed last-resort proxy.
s = remove_between(
    s,
    "    /* No address of it reachable at all (a site blocked by its addresses):",
    "    if (up == SOCK_INVALID) {",
    "late fallback retry after dial failure",
)

# report()'s cut counters and blocked-site acceleration belonged only to
# the removed last-resort Tor route. Ordinary event JSON reporting remains.
s = remove_between(
    s,
    "  /* Counted toward the last way out only while the site works nowhere",
    "  char h[256];",
    "engine report fallback/cut counters",
)


# Remove public-only fallback retry comments and code while preserving the
# normal DNS/alternate-address logic and final unreachable reporting.
s = replace_once(
    s,
    "  /* The same wait where the last way out (--fallback-file) is there and has\\n * carried something lately: the better bet by then. */\\n#define RACE_FB_MS  3000\\n",
    "",
    "fallback race comment",
) if "  /* The same wait where the last way out (--fallback-file) is there and has\\n * carried something lately: the better bet by then. */\\n#define RACE_FB_MS  3000\\n" in s else s

# Remove Tor-specific hooks from the normal ladder; keep the DPI ladder itself.
s = re.sub(r'(?m)^\s*if \(strcmp\(ev, "blocked"\) == 0 && g_cfg\.fallback_kind && !g_cfg\.upstream_kind && fb_site_is\(host\)\) cuts_note\(host, CUT_W_SURE\);\n', "", s)
s = re.sub(r'(?m)^\s*if \(.*?cuts_note\(.*?\);\n', "", s)
s = replace_once(s, "  int site_short = 0;   /* a name whose site the last way out carries: the list quickly (fb_site_is) */\n", "", "site-short ladder state")
s = replace_once(s, "  int no_address = 0;   /* its addresses stopped taking connections in the middle of the ladder */\n", "", "fallback no-address state")
s = replace_once(s, "  int hand_over = 0;    /* the ladder gave up in a way that makes the name the last way out's */\n", "", "fallback hand-over state")
s = replace_once(s, "        if (site_short && a == 0 && !head && c == ATT_PLAIN) wait_ms = race_head;\n", "", "site-short first wait")
s = replace_once(s, "          mid = ++in_batch < (site_short ? BURST_SITE : BURST_BATCH) && a + 1 < ncand;",
                 "          mid = ++in_batch < BURST_BATCH && a + 1 < ncand;", "site-short batch")
s = replace_once(s, "              told = 1; gave_up = 1; no_address = 1;\n", "              told = 1; gave_up = 1;\n", "fallback no-address assignment")
s = replace_once(s, "            if (site_short && a == 0) st.silent++;   /* its site is known to be dropped: one silence is enough */\n", "", "site-short silent count")
s = replace_once(s, "          if (r == ATT_SILENT && head && site_short && st.silent < 2) st.silent = 2;\n", "", "site-short head silence")
s = replace_once(s, "            int per = site_short ? BURST_SITE : BURST_BATCH;\n", "            int per = BURST_BATCH;\n", "site-short batch budget")
s = replace_once(
    s,
    "st.L.max = (ex_recent(key) || (cool_is(key) && !fallback_ok(rq.host))) ? LEG_COOL_MAX : LEG_OPEN;",
    "st.L.max = (ex_recent(key) || cool_is(key)) ? LEG_COOL_MAX : LEG_OPEN;",
    "ladder cooldown rule",
)
s = remove_between(
    s,
    "      /* The last way out's only when the whole list was tried:",
    "      /* Nothing answered: for a while, its next ladders keep fewer connections",
    "fallback ladder hand-over decision",
)
s = replace_once(
    s,
    "        uint64_t race_ms = gave_up && hand_over && fallback_ok(rq.host) && fallback_ok(fbt) && fallback_alive() ? RACE_FB_MS : RACE_MAX_MS;",
    "        uint64_t race_ms = RACE_MAX_MS;",
    "fallback short race",
)
s = remove_between(
    s,
    "  /* Every technique tried and nothing answered (hand_over):",
    "  /* The CDN's copy the network's DNS gave got nowhere:",
    "final fallback proxy attempt",
)
s = s.replace(
    '  /* How it went out, for the Connections list (Tor is said where it is used).\n',
    '  /* How it went out, for the Connections list.\n',
    1,
)

# Remove fallback state resets and locks in engine lifecycle.
s = remove_line(s, "  mutex_init(&g_fb_mx);", "fallback mutex init")
s = remove_line(s, "  mutex_init(&g_cuts_mx);", "cuts mutex init")
s = remove_line(s, "  mutex_init(&g_fbmiss_mx);", "fallback miss mutex init")
s = remove_line(s, "  mutex_init(&g_bg_mx);", "background fallback mutex init")
s = remove_between(
    s,
    "/* The names the last way out carried, forgotten (FALLBACK-FORGET):",
    "/* Everything an engine has learned about hosts and resolvers:",
    "engine fallback forget/drop APIs",
)
s = remove_between(
    s,
    "  mutex_lock(&g_fb_mx);\n  memset(g_fb, 0, sizeof(g_fb));\n  mutex_unlock(&g_fb_mx);\n",
    "  dns_way_forget();",
    "engine fallback reset",
)
s = remove_line(s, "  atomic_store(&g_fb_ok_at, 0);", "engine fallback health reset")
s = remove_line(s, "  atomic_store(&g_stats.fallback, 0);", "engine fallback stats reset")
s = replace_once(
    s,
    '"\\"tls\\":%llu,\\"http\\":%llu,\\"probe_ok\\":%llu,\\"probe_fail\\":%llu,\\"blocked\\":%llu,\\"fallback\\":%llu,"\n',
    '"\\"tls\\":%llu,\\"http\\":%llu,\\"probe_ok\\":%llu,\\"probe_fail\\":%llu,\\"blocked\\":%llu,"\n',
    "engine stats JSON format",
)
s = replace_once(
    s,
    "         (unsigned long long)adblock_total(),\n         (unsigned long long)atomic_load(&g_stats.fallback),\n         (unsigned long long)atomic_load(&g_stats.udp_in));",
    "         (unsigned long long)adblock_total(),\n         (unsigned long long)atomic_load(&g_stats.udp_in));",
    "engine stats JSON arguments",
)
updated["engine_c"] = s

# Embedded regression test: remove the test whose contract was Tor routing.
s = updated["embedded_test"]
s = remove_between(
    s,
    "/* 4. Apps sent through Tor on a phone:",
    "  printf(\"  a phone's app picked for Tor: known by the tunnel's note: OK\\n\");\n",
    "embedded app Tor routing test",
)
updated["embedded_test"] = s

# Final fail-closed checks for stale runtime API names in the edited C files.
runtime_patterns = [
    r"\bappof_tor(?:_add|_del|_clear|_any)?\b",
    r"\bconns_tor(?:_add|_del|_clear)?\b",
    r"\bconns_in_range\b",
    r"\bCONN_TOR\b",
    r"\bengine_(?:load_fallback|fallback_forget|fallback_drop)\b",
    r"\b(?:fallback_kind|fallback_host|fallback_port|fallback_user|fallback_pass|fallback_ref|fallback_ok|fallback_alive|fallback_listening|via_fallback|app_via_tor|fb_put|fb_drop|fb_site_is|fb_is|cuts_note|cuts_many|cuts_freeze|bg_search|bg_start|udp_app_tor|t_proxy_greeted|t_proxy_gone|t_proxy_said)\b",
    r"\b(?:g_fb|g_cuts|g_fbmiss|g_bg|g_npick|g_pick|g_gen|g_ntor|g_torr|g_tor)\b",
    r"APP-TOR|APP-UNTOR|TOR-CLEAR|UNTOR |--fallback-file|libtor\.so|liblyrebird\.so",
]
scan_keys = ["appof_h", "appof_c", "conns_h", "conns_c", "engine_h", "engine_c", "main_c", "embedded_test"]
leftovers = []
for key in scan_keys:
    for pat in runtime_patterns:
        for match in re.finditer(pat, updated[key], flags=re.I):
            excerpt = updated[key][max(0, match.start() - 70):min(len(updated[key]), match.end() + 70)]
            excerpt = " ".join(excerpt.split())
            leftovers.append(f"{key}: {excerpt}")
if leftovers:
    raise RuntimeError("Tor runtime references remain:\n" + "\n".join(leftovers))

# Ensure independent features are still represented in their source modules.
required = {
    "conns_c": ["conns_blocked", "conns_only_skip", "conns_apps_emit", "conns_emit"],
    "engine_h": ["upstream_kind", "engine_load_upstream", "ENGINE_FAKE_NET_MAX"],
    "engine_c": ["upstream_ref", "engine_load_upstream", "cool_drop", "burst_take", "ladder_start"],
    "main_c": ["--upstream-file", "BLOCK-CLEAR", "ONLY-CLEAR", "APP-SELF ", "APPS"],
    "appof_c": ["appof_whose", "appof_emit", "appof_self"],
}
for key, needles in required.items():
    for needle in needles:
        if needle not in updated[key]:
            raise RuntimeError(f"preservation check failed: {key} lost {needle!r}")

# Write only after every transformation and check above has succeeded.
for key, path in FILES.items():
    if updated[key] != original[key]:
        path.write_text(updated[key], encoding="utf-8", newline="\n")

print("Tor-only native app-routing, command protocol and fallback paths removed.")
print("Preserved: DPI strategy ladder, own-server upstream, DNS, UDP relay, BLOCK/ONLY and app attribution.")
print("Source-only edit complete; no build or APK task was invoked.")
