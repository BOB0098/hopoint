package core

// NodeSpec is one node's fields as the app stores them, before any Xray
// syntax exists. It is the same shape the Kotlin golden export writes
// (app/src/test/java/com/mallocgfw/app/model/OutboundGoldenExportTest.kt),
// so a diff test can feed both assemblers the same input.
type NodeSpec struct {
	Protocol string `json:"protocol"` // VLESS, VMESS, TROJAN, SHADOWSOCKS, SOCKS, HTTP
	Address  string `json:"address"`
	Port     int    `json:"port"`

	UserID   string `json:"userId"`
	Password string `json:"password"`
	Username string `json:"username"`

	VlessEncryption string `json:"vlessEncryption"`
	VlessFlow       string `json:"vlessFlow"`
	VmessSecurity   string `json:"vmessSecurity"`

	Transport string `json:"transport"` // TCP, WS, GRPC, HTTP2, HTTP_UPGRADE, XHTTP, KCP
	Security  string `json:"security"`  // NONE, TLS, REALITY

	Host        string `json:"host"`
	Path        string `json:"path"`
	ServiceName string `json:"serviceName"`
	ServerName  string `json:"serverName"`
	Fingerprint string `json:"fingerprint"`
	Alpn        string `json:"alpn"`

	AllowInsecure        bool   `json:"allowInsecure"`
	PinnedPeerCertSha256 string `json:"pinnedPeerCertSha256"`
	VerifyPeerCertByName string `json:"verifyPeerCertByName"`
	RealityPublicKey     string `json:"realityPublicKey"`
	RealityShortID       string `json:"realityShortId"`
	RealitySpiderX       string `json:"realitySpiderX"`

	KcpHeaderType string `json:"kcpHeaderType"`
	KcpSeed       string `json:"kcpSeed"`

	ShadowsocksMethod string `json:"shadowsocksMethod"`
	HttpHeaders       string `json:"httpHeaders"`

	HysteriaAuth           string `json:"hysteriaAuth"`
	HysteriaUdpIdleTimeout string `json:"hysteriaUdpIdleTimeout"`
	HysteriaObfsPassword   string `json:"hysteriaObfsPassword"`

	WireGuardSecretKey      string `json:"wireGuardSecretKey"`
	WireGuardPublicKey      string `json:"wireGuardPublicKey"`
	WireGuardPreSharedKey   string `json:"wireGuardPreSharedKey"`
	WireGuardLocalAddresses string `json:"wireGuardLocalAddresses"`
	WireGuardAllowedIps     string `json:"wireGuardAllowedIps"`
	WireGuardReserved       string `json:"wireGuardReserved"`
	WireGuardMtu            string `json:"wireGuardMtu"`
	WireGuardWorkers        string `json:"wireGuardWorkers"`
	WireGuardKeepAlive      string `json:"wireGuardKeepAlive"`
	WireGuardDomainStrategy string `json:"wireGuardDomainStrategy"`
	WireGuardNoKernelTun    bool   `json:"wireGuardNoKernelTun"`
}

// Golden is one fixture file: the node, and the outbound the Kotlin
// assembler produced for it.
type Golden struct {
	Name     string         `json:"name"`
	Node     NodeSpec       `json:"node"`
	Expected map[string]any `json:"expected"`
}
