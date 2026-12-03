package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"net/http/httputil"
	"net/url"
	"os"
	"strings"
	"sync"
	"time"

	"hteam/modx-autongocngay/internal/launcher"
)

type App struct {
	baseDir    string
	runnerPort int
	jvm        *launcher.JVMRunner
	proxy      *httputil.ReverseProxy
	httpClient *http.Client
	stopCh     chan struct{}
	stopOnce   sync.Once
}

func NewApp(baseDir string) *App {
	port := 20316
	targetURL, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", port))
	rp := httputil.NewSingleHostReverseProxy(targetURL)
	rp.FlushInterval = -1
	rp.ErrorHandler = func(w http.ResponseWriter, r *http.Request, err error) {
		if strings.HasPrefix(r.URL.Path, "/api/live/") {
			w.WriteHeader(http.StatusServiceUnavailable)
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		w.WriteHeader(http.StatusServiceUnavailable)
		_, _ = w.Write([]byte(`{"ok":false,"error":"JVM Runner đang khởi động, vui lòng thử lại sau giây lát..."}`))
	}
	return &App{
		baseDir:    baseDir,
		runnerPort: port,
		jvm:        launcher.NewJVMRunner(baseDir, port),
		proxy:      rp,
		httpClient: &http.Client{Timeout: 8 * time.Second},
		stopCh:     make(chan struct{}),
	}
}

func (a *App) SetGoPort(port int) {
	a.jvm.SetGoPort(port)
}

func (a *App) Startup() error {
	err := a.jvm.Start()
	go a.autoTrimLoop()
	return err
}

func (a *App) autoTrimLoop() {
	ticker := time.NewTicker(45 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-a.stopCh:
			return
		case <-ticker.C:
			a.jvm.TrimWorkingSet()
		}
	}
}

func (a *App) StopAllAccounts() {
	u := fmt.Sprintf("http://127.0.0.1:%d/api/accounts/action", a.runnerPort)
	_, _ = a.httpClient.Post(u, "application/json", strings.NewReader(`{"action":"stop_all"}`))
}

func (a *App) Shutdown() {
	a.stopOnce.Do(func() {
		close(a.stopCh)
	})
	u := fmt.Sprintf("http://127.0.0.1:%d/api/accounts/action", a.runnerPort)
	_, _ = a.httpClient.Post(u, "application/json", strings.NewReader(`{"action":"stop_all_force"}`))
	time.Sleep(150 * time.Millisecond)
	a.jvm.Stop()
}

func (a *App) HTTPHandler(staticFS fs.FS, iconBytes []byte) http.Handler {
	mux := http.NewServeMux()
	fileServer := http.FileServer(http.FS(staticFS))

	mux.HandleFunc("/favicon.ico", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "image/x-icon")
		_, _ = w.Write(iconBytes)
	})

	mux.HandleFunc("/api/sys/trim", func(w http.ResponseWriter, r *http.Request) {
		u := fmt.Sprintf("http://127.0.0.1:%d/api/sys/trim", a.runnerPort)
		resp, err := a.httpClient.Post(u, "application/json", strings.NewReader(`{}`))
		if err == nil {
			_ = resp.Body.Close()
		}
		a.jvm.TrimWorkingSet()
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		goMB := launcher.GetProcessMemoryMB(os.Getpid())
		jvmMB := a.jvm.MemoryMB()
		_, _ = fmt.Fprintf(w, `{"ok":true,"goRamMb":%d,"jvmRamMb":%d}`, goMB, jvmMB)
	})

	mux.HandleFunc("/api/sys/quit", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		_, _ = w.Write([]byte(`{"ok":true}`))
		go func() {
			time.Sleep(150 * time.Millisecond)
			launcher.RequestTrayQuit()
		}()
	})

	mux.HandleFunc("/api/sys/export-stats", a.handleExportStats)
	mux.HandleFunc("/api/captcha/check", a.handleCaptchaCheck)
	mux.HandleFunc("/api/captcha/solve", a.handleCaptchaSolve)

	mux.HandleFunc("/api/state", func(w http.ResponseWriter, r *http.Request) {
		u := fmt.Sprintf("http://127.0.0.1:%d/api/state", a.runnerPort)
		resp, err := a.httpClient.Get(u)
		if err != nil {
			w.Header().Set("Content-Type", "application/json; charset=utf-8")
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = w.Write([]byte(`{"ok":false,"error":"Đang khởi động JVM Runner..."}`))
			return
		}
		defer resp.Body.Close()
		body, _ := io.ReadAll(resp.Body)
		goMB := launcher.GetProcessMemoryMB(os.Getpid())
		jvmWinMB := a.jvm.MemoryMB()
		if len(body) > 2 && body[0] == '{' {
			extra := fmt.Sprintf(`{"goRamMb":%d,"jvmWorkingSetMb":%d,`, goMB, jvmWinMB)
			merged := append([]byte(extra), body[1:]...)
			w.Header().Set("Content-Type", "application/json; charset=utf-8")
			w.Header().Set("Cache-Control", "no-store")
			_, _ = w.Write(merged)
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		_, _ = w.Write(body)
	})

	mux.HandleFunc("/api/", func(w http.ResponseWriter, r *http.Request) {
		a.proxy.ServeHTTP(w, r)
	})

	mux.Handle("/", fileServer)
	return mux
}

func (a *App) handleExportStats(w http.ResponseWriter, r *http.Request) {
	u := fmt.Sprintf("http://127.0.0.1:%d/api/state", a.runnerPort)
	resp, err := a.httpClient.Get(u)
	if err != nil {
		http.Error(w, "Runner chưa sẵn sàng", http.StatusServiceUnavailable)
		return
	}
	defer resp.Body.Close()

	var snap struct {
		Today  string `json:"today"`
		Totals struct {
			Gem        int64 `json:"gem"`
			Ruby       int64 `json:"ruby"`
			Gold       int64 `json:"gold"`
			GemToday   int64 `json:"gemToday"`
			RubyToday  int64 `json:"rubyToday"`
			GoldToday  int64 `json:"goldToday"`
			DoneCount  int   `json:"doneCount"`
			TotalCount int   `json:"totalCount"`
		} `json:"totals"`
		Accounts []struct {
			ID          string `json:"id"`
			User        string `json:"user"`
			CharName    string `json:"charName"`
			ServerName  string `json:"serverName"`
			GenderName  string `json:"genderName"`
			Power       int64  `json:"power"`
			Gem         int64  `json:"gem"`
			GemToday    int64  `json:"gemToday"`
			Ruby        int64  `json:"ruby"`
			RubyToday   int64  `json:"rubyToday"`
			Gold        int64  `json:"gold"`
			GoldToday   int64  `json:"goldToday"`
			Gained      int64  `json:"gained"`
			Target      int64  `json:"target"`
			DayDone     bool   `json:"dayDone"`
			DoneWhy     string `json:"doneWhy"`
			TargetMapNm string `json:"targetMapName"`
		} `json:"accounts"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&snap); err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}

	csvEsc := func(s string) string {
		return `"` + strings.ReplaceAll(s, `"`, `""`) + `"`
	}

	var buf bytes.Buffer
	buf.Write([]byte{0xEF, 0xBB, 0xBF})
	buf.WriteString("ID,Tài khoản,Nhân vật,Vũ trụ,Hành tinh,Sức mạnh,Ngọc xanh,Ngọc xanh hôm nay,Hồng ngọc,Hồng ngọc hôm nay,Vàng,Vàng hôm nay,Tiến độ,Trạng thái ngày,Map farm\r\n")
	for _, acc := range snap.Accounts {
		stDay := "Chưa xong"
		if acc.DayDone {
			if acc.DoneWhy != "" {
				stDay = "DONE (" + acc.DoneWhy + ")"
			} else {
				stDay = "DONE"
			}
		}
		_, _ = fmt.Fprintf(&buf, "%s,%s,%s,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d/%d,%s,%s\r\n",
			csvEsc(acc.ID), csvEsc(acc.User), csvEsc(acc.CharName), csvEsc(acc.ServerName), csvEsc(acc.GenderName),
			acc.Power, acc.Gem, acc.GemToday, acc.Ruby, acc.RubyToday, acc.Gold, acc.GoldToday,
			acc.Gained, acc.Target, csvEsc(stDay), csvEsc(acc.TargetMapNm),
		)
	}
	_, _ = fmt.Fprintf(&buf, "%s,%s,%s,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d/%d,%s,%s\r\n",
		csvEsc("TỔNG"), csvEsc("TOÀN DÀN"), csvEsc(fmt.Sprintf("%d acc", snap.Totals.TotalCount)), csvEsc("-"), csvEsc("-"),
		0, snap.Totals.Gem, snap.Totals.GemToday, snap.Totals.Ruby, snap.Totals.RubyToday, snap.Totals.Gold, snap.Totals.GoldToday,
		snap.Totals.DoneCount, snap.Totals.TotalCount, csvEsc("TỔNG KẾT NGÀY "+snap.Today), csvEsc("-"),
	)
	w.Header().Set("Content-Type", "text/csv; charset=utf-8")
	w.Header().Set("Content-Disposition", fmt.Sprintf(`attachment; filename="ThongKe_NgocNgay_%s.csv"`, snap.Today))
	_, _ = w.Write(buf.Bytes())
}
