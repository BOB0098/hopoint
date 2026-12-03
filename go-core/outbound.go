package core

import (
	"errors"
	"fmt"
	"sort"
	"strconv"
	"strings"
)

// The client name this app sends on gRPC, kept equal to ManualNodeFactory's
// GRPC_CLIENT_USER_AGENT.
const grpcClientUserAgent = "Shadowrocket/2.2.62"

// BuildOutbound assembles the Xray outbound for one node, the same JSON
// ManualNodeFactory.buildOutboundConfig produces.
//
// It is a port, not a redesign: every field is written in the same order and
// under the same condition as the Kotlin code, so the diff test can compare
// the two trees without allowances. Errors carry the same meaning as the
// Kotlin `require` failures.
func BuildOutbound(n NodeSpec) (map[string]any, error) {
	switch strings.ToUpper(n.Protocol) {
	case "VLESS":
		return buildVless(n)
	case "VMESS":
		return buildVmess(n)
	case "TROJAN":
		return buildTrojan(n)
	case "SHADOWSOCKS":
		return buildShadowsocks(n)
	case "SOCKS":
		return buildSocks(n)
	case "HTTP":
		return buildHTTP(n)
	case "HYSTERIA":
		return buildHysteria(n)
	case "WIREGUARD":
		return buildWireGuard(n)
	default:
		return nil, fmt.Errorf("unsupported protocol %q", n.Protocol)
	}
}

func buildVless(n NodeSpec) (map[string]any, error) {
	if strings.TrimSpace(n.UserID) == "" {
		return nil, errors.New("VLESS needs a UUID")
	}
	settings := map[string]any{
		"address":    n.Address,
		"port":       n.Port,
		"id":         strings.TrimSpace(n.UserID),
		"encryption": orDefault(n.VlessEncryption, "none"),
	}
	if flow := strings.TrimSpace(n.VlessFlow); flow != "" {
		settings["flow"] = flow
	}
	return map[string]any{
		"protocol":       "vless",
		"settings":       settings,
		"streamSettings": buildStreamSettings(n, n.Security),
	}, nil
}

func buildVmess(n NodeSpec) (map[string]any, error) {
	if strings.TrimSpace(n.UserID) == "" {
		return nil, errors.New("VMess needs a UUID")
	}
	return map[string]any{
		"protocol": "vmess",
		"settings": map[string]any{
			"address":  n.Address,
			"port":     n.Port,
			"id":       strings.TrimSpace(n.UserID),
			"security": orDefault(n.VmessSecurity, "auto"),
		},
		"streamSettings": buildStreamSettings(n, n.Security),
	}, nil
}

func buildTrojan(n NodeSpec) (map[string]any, error) {
	password := strings.TrimSpace(n.Password)
	if password == "" {
		return nil, errors.New("Trojan needs a password")
	}
	// Trojan is always TLS, whatever the draft said.
	return map[string]any{
		"protocol": "trojan",
		"settings": map[string]any{
			"address":  n.Address,
			"port":     n.Port,
			"password": password,
		},
		"streamSettings": buildStreamSettings(n, "TLS"),
	}, nil
}

func buildShadowsocks(n NodeSpec) (map[string]any, error) {
	password := strings.TrimSpace(n.Password)
	if password == "" {
		return nil, errors.New("Shadowsocks needs a password or key")
	}
	return map[string]any{
		"protocol": "shadowsocks",
		"settings": map[string]any{
			"address":  n.Address,
			"port":     n.Port,
			"method":   n.ShadowsocksMethod,
			"password": password,
		},
		"streamSettings": buildStreamSettings(n, n.Security),
	}, nil
}

func buildSocks(n NodeSpec) (map[string]any, error) {
	settings := map[string]any{"address": n.Address, "port": n.Port}
	if user := strings.TrimSpace(n.Username); user != "" {
		settings["user"] = user
	}
	if pass := strings.TrimSpace(n.Password); pass != "" {
		settings["pass"] = pass
	}
	out := map[string]any{"protocol": "socks", "settings": settings}
	if n.Security == "TLS" {
		out["streamSettings"] = buildPlainTLS(n)
	}
	return out, nil
}

func buildHTTP(n NodeSpec) (map[string]any, error) {
	settings := map[string]any{"address": n.Address, "port": n.Port}
	if user := strings.TrimSpace(n.Username); user != "" {
		settings["user"] = user
	}
	if pass := strings.TrimSpace(n.Password); pass != "" {
		settings["pass"] = pass
	}
	if headers := parseHTTPHeaders(n.HttpHeaders); len(headers) > 0 {
		settings["headers"] = headers
	}
	out := map[string]any{"protocol": "http", "settings": settings}
	if n.Security == "TLS" {
		out["streamSettings"] = buildPlainTLS(n)
	}
	return out, nil
}

// buildWireGuard mirrors buildWireGuardOutbound. Xray takes the endpoint as
// one "host:port" string, and local addresses without a prefix get /32 or
// /128, exactly as the Kotlin helper does.
func buildWireGuard(n NodeSpec) (map[string]any, error) {
	secretKey := strings.TrimSpace(n.WireGuardSecretKey)
	publicKey := strings.TrimSpace(n.WireGuardPublicKey)
	if secretKey == "" {
		return nil, errors.New("WireGuard needs the client private key")
	}
	if publicKey == "" {
		return nil, errors.New("WireGuard needs the peer public key")
	}
	settings := map[string]any{"secretKey": secretKey}
	if addresses := splitList(hostPrefixed(n.WireGuardLocalAddresses)); len(addresses) > 0 {
		settings["address"] = toAny(addresses)
	}
	peer := map[string]any{
		"endpoint":  fmt.Sprintf("%s:%d", n.Address, n.Port),
		"publicKey": publicKey,
	}
	putIf(peer, "preSharedKey", n.WireGuardPreSharedKey)
	if keepAlive, err := parseNonNegativeInt(n.WireGuardKeepAlive); err == nil {
		peer["keepAlive"] = keepAlive
	}
	if allowed := splitList(n.WireGuardAllowedIps); len(allowed) > 0 {
		peer["allowedIPs"] = toAny(allowed)
	}
	settings["peers"] = []any{peer}
	settings["noKernelTun"] = n.WireGuardNoKernelTun
	if mtu, err := parsePositiveInt(n.WireGuardMtu); err == nil {
		settings["mtu"] = mtu
	}
	reserved, err := parseReserved(n.WireGuardReserved)
	if err != nil {
		return nil, err
	}
	if len(reserved) > 0 {
		values := make([]any, len(reserved))
		for i, v := range reserved {
			values[i] = v
		}
		settings["reserved"] = values
	}
	if workers, err := parsePositiveInt(n.WireGuardWorkers); err == nil {
		settings["workers"] = workers
	}
	strategy := strings.TrimSpace(n.WireGuardDomainStrategy)
	if strategy == "" {
		strategy = "ForceIP"
	}
	settings["domainStrategy"] = strategy
	return map[string]any{"protocol": "wireguard", "settings": settings}, nil
}

// hostPrefixed turns "10.0.0.2, fd00::2" into "10.0.0.2/32, fd00::2/128";
// entries that already carry a prefix are left alone.
func hostPrefixed(raw string) string {
	entries := splitList(raw)
	for i, entry := range entries {
		switch {
		case strings.Contains(entry, "/"):
		case strings.Contains(entry, ":"):
			entries[i] = entry + "/128"
		default:
			entries[i] = entry + "/32"
		}
	}
	return strings.Join(entries, ", ")
}

func splitList(raw string) []string {
	var out []string
	for _, part := range strings.FieldsFunc(raw, func(r rune) bool { return r == ',' || r == '\n' }) {
		if v := strings.TrimSpace(part); v != "" {
			out = append(out, v)
		}
	}
	return out
}

func parseNonNegativeInt(raw string) (int, error) {
	value, err := strconv.Atoi(strings.TrimSpace(raw))
	if err != nil {
		return 0, err
	}
	if value < 0 {
		return 0, errors.New("negative")
	}
	return value, nil
}

// parseReserved: blank means none; otherwise exactly three values in 0..255.
func parseReserved(raw string) ([]int, error) {
	if strings.TrimSpace(raw) == "" {
		return nil, nil
	}
	values := splitList(raw)
	if len(values) != 3 {
		return nil, errors.New("WireGuard reserved must be exactly three numbers, e.g. 1,2,3")
	}
	out := make([]int, 3)
	for i, v := range values {
		n, err := strconv.Atoi(v)
		if err != nil || n < 0 || n > 255 {
			return nil, errors.New("WireGuard reserved must be three numbers from 0 to 255, e.g. 1,2,3")
		}
		out[i] = n
	}
	return out, nil
}

// buildHysteria mirrors buildHysteriaOutbound: QUIC transport, TLS mandatory,
// and the Salamander obfuscation as an Xray finalmask.
func buildHysteria(n NodeSpec) (map[string]any, error) {
	auth := strings.TrimSpace(n.HysteriaAuth)
	if auth == "" {
		return nil, errors.New("Hysteria2 needs an auth password")
	}
	if strings.TrimSpace(n.ServerName) == "" {
		return nil, errors.New("Hysteria2 needs a TLS Server Name / SNI")
	}
	stream := map[string]any{
		"network":     "hysteria",
		"security":    "tls",
		"tlsSettings": buildTLSSettings(n, ""),
	}
	hysteria := map[string]any{"version": 2, "auth": auth}
	if idle, err := parsePositiveInt(n.HysteriaUdpIdleTimeout); err == nil {
		hysteria["udpIdleTimeout"] = idle
	}
	stream["hysteriaSettings"] = hysteria
	if password := strings.TrimSpace(n.HysteriaObfsPassword); password != "" {
		stream["finalmask"] = map[string]any{
			"udp": []any{
				map[string]any{
					"type":     "salamander",
					"settings": map[string]any{"password": password},
				},
			},
		}
	}
	return map[string]any{
		"protocol": "hysteria",
		"settings": map[string]any{
			"version": 2,
			"address": n.Address,
			"port":    n.Port,
		},
		"streamSettings": stream,
	}, nil
}

func parsePositiveInt(raw string) (int, error) {
	value, err := strconv.Atoi(strings.TrimSpace(raw))
	if err != nil {
		return 0, err
	}
	if value <= 0 {
		return 0, errors.New("not positive")
	}
	return value, nil
}

// buildStreamSettings mirrors buildCommonStreamSettings: transport block,
// then the security block.
func buildStreamSettings(n NodeSpec, security string) map[string]any {
	stream := map[string]any{
		"network":  transportWire(n.Transport),
		"security": strings.ToLower(security),
	}
	switch strings.ToUpper(n.Transport) {
	case "WS":
		ws := map[string]any{}
		putIf(ws, "path", n.Path)
		putIf(ws, "host", n.Host)
		stream["wsSettings"] = ws
	case "GRPC":
		grpc := map[string]any{"user_agent": grpcClientUserAgent}
		putIf(grpc, "serviceName", n.ServiceName)
		authority := strings.TrimSpace(n.Host)
		if authority == "" {
			authority = strings.TrimSpace(n.ServerName)
		}
		if authority != "" {
			grpc["authority"] = authority
		}
		stream["grpcSettings"] = grpc
	case "HTTP2":
		h2 := map[string]any{}
		if host := strings.TrimSpace(n.Host); host != "" {
			h2["host"] = []any{host}
		}
		putIf(h2, "path", n.Path)
		stream["httpSettings"] = h2
	case "HTTP_UPGRADE":
		hu := map[string]any{}
		putIf(hu, "host", n.Host)
		putIf(hu, "path", n.Path)
		stream["httpupgradeSettings"] = hu
	case "XHTTP":
		xh := map[string]any{}
		putIf(xh, "host", n.Host)
		putIf(xh, "path", n.Path)
		stream["xhttpSettings"] = xh
	case "KCP":
		header := orDefault(n.KcpHeaderType, "none")
		kcp := map[string]any{"header": map[string]any{"type": header}}
		putIf(kcp, "seed", n.KcpSeed)
		stream["kcpSettings"] = kcp
	}

	switch strings.ToUpper(security) {
	case "TLS":
		defaultAlpn := ""
		if strings.ToUpper(n.Transport) == "GRPC" {
			defaultAlpn = "h2,http/1.1"
		}
		stream["tlsSettings"] = buildTLSSettings(n, defaultAlpn)
	case "REALITY":
		reality := map[string]any{
			"serverName": strings.TrimSpace(n.ServerName),
			"publicKey":  strings.TrimSpace(n.RealityPublicKey),
		}
		putIf(reality, "fingerprint", n.Fingerprint)
		if strings.ToUpper(n.Transport) == "GRPC" {
			values := splitCSV(n.Alpn)
			if len(values) == 0 {
				values = []string{"h2", "http/1.1"}
			}
			reality["alpn"] = toAny(values)
		}
		putIf(reality, "shortId", n.RealityShortID)
		putIf(reality, "spiderX", n.RealitySpiderX)
		stream["realitySettings"] = reality
	}
	return stream
}

func buildPlainTLS(n NodeSpec) map[string]any {
	return map[string]any{
		"network":     "tcp",
		"security":    "tls",
		"tlsSettings": buildTLSSettings(n, ""),
	}
}

// buildTLSSettings mirrors buildTlsSettings, including the legacy
// allowInsecure marker: it is written only when nothing pins the certificate.
func buildTLSSettings(n NodeSpec, defaultAlpn string) map[string]any {
	tls := map[string]any{}
	putIf(tls, "serverName", n.ServerName)
	putIf(tls, "fingerprint", n.Fingerprint)
	pin := normalizeCertSha256List(n.PinnedPeerCertSha256)
	names := normalizeCSV(n.VerifyPeerCertByName)
	if pin != "" {
		tls["pinnedPeerCertSha256"] = pin
	}
	if names != "" {
		tls["verifyPeerCertByName"] = names
	}
	if n.AllowInsecure && pin == "" && names == "" {
		tls["allowInsecure"] = true
	}
	alpn := strings.TrimSpace(n.Alpn)
	if alpn == "" {
		alpn = defaultAlpn
	}
	if values := splitCSV(alpn); len(values) > 0 {
		tls["alpn"] = toAny(values)
	}
	return tls
}

func parseHTTPHeaders(raw string) map[string]any {
	headers := map[string]any{}
	for _, line := range strings.Split(raw, "\n") {
		line = strings.TrimSpace(line)
		if line == "" {
			continue
		}
		sep := strings.Index(line, ":")
		if sep <= 0 || sep >= len(line)-1 {
			continue
		}
		headers[line[:sep]] = strings.TrimSpace(line[sep+1:])
	}
	return headers
}

func transportWire(value string) string {
	switch strings.ToUpper(value) {
	case "WS":
		return "ws"
	case "GRPC":
		return "grpc"
	case "HTTP2":
		return "http"
	case "HTTP_UPGRADE":
		return "httpupgrade"
	case "XHTTP":
		return "xhttp"
	case "KCP":
		return "kcp"
	default:
		return "tcp"
	}
}

// normalizeCertSha256List: comma separated, colons dropped, lowercase, and
// every value must be 64 hex characters.
func normalizeCertSha256List(raw string) string {
	values := splitCSV(strings.ReplaceAll(raw, ":", ""))
	for i, v := range values {
		values[i] = strings.ToLower(v)
	}
	if len(values) == 0 {
		return ""
	}
	return strings.Join(values, ",")
}

func normalizeCSV(raw string) string {
	return strings.Join(splitCSV(raw), ",")
}

func splitCSV(raw string) []string {
	var out []string
	for _, part := range strings.Split(raw, ",") {
		if v := strings.TrimSpace(part); v != "" {
			out = append(out, v)
		}
	}
	return out
}

func toAny(values []string) []any {
	out := make([]any, len(values))
	for i, v := range values {
		out[i] = v
	}
	return out
}

func orDefault(value, fallback string) string {
	if v := strings.TrimSpace(value); v != "" {
		return v
	}
	return fallback
}

func putIf(target map[string]any, key, value string) {
	if v := strings.TrimSpace(value); v != "" {
		target[key] = v
	}
}

// sortedKeys is for readable diffs.
func sortedKeys(m map[string]any) []string {
	keys := make([]string, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	return keys
}
