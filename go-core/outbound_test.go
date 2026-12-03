package core

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"testing"
)

// The fixtures are written by the app's own assembler:
//
//	NODEPICK_GOLDEN=1 ./gradlew :app:testDebugUnitTest \
//	    --tests "com.mallocgfw.app.model.OutboundGoldenExportTest"
//
// A failure here means the Go port and the Kotlin assembler disagree; both
// are supposed to produce byte-identical trees for the same node.
func TestOutboundMatchesKotlinGolden(t *testing.T) {
	paths, err := filepath.Glob(filepath.Join("testdata", "*.json"))
	if err != nil {
		t.Fatal(err)
	}
	if len(paths) == 0 {
		t.Fatal("no fixtures in testdata/; export them from the app first")
	}
	sort.Strings(paths)
	for _, path := range paths {
		path := path
		t.Run(filepath.Base(path), func(t *testing.T) {
			raw, err := os.ReadFile(path)
			if err != nil {
				t.Fatal(err)
			}
			var golden Golden
			if err := json.Unmarshal(raw, &golden); err != nil {
				t.Fatalf("%s: %v", path, err)
			}
			got, err := BuildOutbound(golden.Node)
			if err != nil {
				t.Fatalf("BuildOutbound: %v", err)
			}
			// Normalise through JSON so ints and float64 compare alike.
			normalised, err := roundTrip(got)
			if err != nil {
				t.Fatal(err)
			}
			if diffs := diffValues("", golden.Expected, normalised); len(diffs) > 0 {
				for _, d := range diffs {
					t.Errorf("%s: %s", golden.Name, d)
				}
			}
		})
	}
}

func roundTrip(v map[string]any) (map[string]any, error) {
	raw, err := json.Marshal(v)
	if err != nil {
		return nil, err
	}
	var out map[string]any
	if err := json.Unmarshal(raw, &out); err != nil {
		return nil, err
	}
	return out, nil
}

// diffValues reports every path where want and got differ, so one test run
// shows all the porting mistakes instead of only the first.
func diffValues(path string, want, got any) []string {
	switch w := want.(type) {
	case map[string]any:
		g, ok := got.(map[string]any)
		if !ok {
			return []string{fmt.Sprintf("%s: want object, got %T", path, got)}
		}
		var out []string
		keys := make([]string, 0, len(w)+len(g))
		for k := range w {
			keys = append(keys, k)
		}
		for k := range g {
			if _, seen := w[k]; !seen {
				keys = append(keys, k)
			}
		}
		sort.Strings(keys)
		for _, k := range keys {
			child := k
			if path != "" {
				child = path + "." + k
			}
			wv, inWant := w[k]
			gv, inGot := g[k]
			switch {
			case !inGot:
				out = append(out, child+": missing in Go output")
			case !inWant:
				out = append(out, child+": unexpected in Go output")
			default:
				out = append(out, diffValues(child, wv, gv)...)
			}
		}
		return out
	case []any:
		g, ok := got.([]any)
		if !ok {
			return []string{fmt.Sprintf("%s: want array, got %T", path, got)}
		}
		if len(w) != len(g) {
			return []string{fmt.Sprintf("%s: want %d items, got %d", path, len(w), len(g))}
		}
		var out []string
		for i := range w {
			out = append(out, diffValues(fmt.Sprintf("%s[%d]", path, i), w[i], g[i])...)
		}
		return out
	default:
		if fmt.Sprint(want) != fmt.Sprint(got) {
			return []string{fmt.Sprintf("%s: want %v (%T), got %v (%T)", path, want, want, got, got)}
		}
		return nil
	}
}
