package mihomocheck

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestCheckClassifiesMihomoLoadResults(t *testing.T) {
	valid := Check(map[string]any{"type": "socks5", "name": "socks", "server": "proxy.example", "port": 1080})
	if valid.Status != Supported {
		t.Fatalf("valid proxy status=%q reason=%q", valid.Status, valid.Reason)
	}

	unsupported := Check(map[string]any{"type": "not-a-mihomo-protocol", "name": "invalid"})
	if unsupported.Status != Unsupported || unsupported.Reason == "" {
		t.Fatalf("unsupported proxy result=%+v", unsupported)
	}

	invalid := Check(map[string]any{"type": "socks5", "name": "invalid", "server": "proxy.example", "port": 70000})
	if invalid.Status != Failed || invalid.Reason == "" {
		t.Fatalf("invalid proxy result=%+v", invalid)
	}
}

func TestCheckKeepsUnsafeResourcesOutOfCoreConstruction(t *testing.T) {
	secret := "do-not-copy-this-private-key"
	config, err := Configuration("SSH", json.RawMessage(`{"type":"ssh","server":"proxy.example","port":22,"private-key":"do-not-copy-this-private-key"}`))
	if err != nil {
		t.Fatal(err)
	}
	result := Check(config)
	if result.Status != Failed || result.Reason == "" {
		t.Fatalf("SSH path result=%+v", result)
	}
	if strings.Contains(result.Reason, secret) {
		t.Fatalf("SSH credential leaked in reason %q", result.Reason)
	}

	for _, kind := range []string{"zerotier", "easytier"} {
		result := Check(map[string]any{"type": kind})
		if result.Status != Failed || result.Reason == "" {
			t.Fatalf("%s result=%+v", kind, result)
		}
	}
	tailscale := Check(map[string]any{"type": "tailscale"})
	if tailscale.Status != Unsupported || tailscale.Reason == "" {
		t.Fatalf("tailscale result=%+v", tailscale)
	}
}
