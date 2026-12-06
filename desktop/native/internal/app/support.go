package app

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"strings"
	"time"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/m3"
	"github.com/egoist/mygo/ui"
)

type supportFormState struct {
	open                 bool
	kind                 string
	name, email, message string
	busy                 task
	status               string
}

func postSupport(ctx context.Context, baseURL, kind string, body any) error {
	baseURL = strings.TrimRight(strings.TrimSpace(baseURL), "/")
	if baseURL == "" || !(strings.HasPrefix(baseURL, "https://") || strings.HasPrefix(baseURL, "http://127.0.0.1:") || strings.HasPrefix(baseURL, "http://localhost:")) {
		return fmt.Errorf("Harmonix support is not configured")
	}
	path := map[string]string{"feedback": "feedback", "contact": "contact"}[kind]
	if path == "" {
		return fmt.Errorf("unsupported support message")
	}
	encoded, err := json.Marshal(body)
	if err != nil {
		return err
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, baseURL+"/api/v1/"+path, bytes.NewReader(encoded))
	if err != nil {
		return err
	}
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Accept", "application/json")
	response, err := (&http.Client{Timeout: 15 * time.Second}).Do(request)
	if err != nil {
		return err
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode >= 300 {
		return fmt.Errorf("support request failed (HTTP %d)", response.StatusCode)
	}
	return nil
}

func postSupportCrash(ctx context.Context, baseURL string, report map[string]string) error {
	baseURL = strings.TrimRight(strings.TrimSpace(baseURL), "/")
	if baseURL == "" || !(strings.HasPrefix(baseURL, "https://") || strings.HasPrefix(baseURL, "http://127.0.0.1:") || strings.HasPrefix(baseURL, "http://localhost:")) {
		return fmt.Errorf("Harmonix support is not configured")
	}
	encoded, err := json.Marshal(map[string]any{"diagnosticsSharingEnabled": true, "report": report})
	if err != nil {
		return err
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, baseURL+"/api/v1/crash-reports", bytes.NewReader(encoded))
	if err != nil {
		return err
	}
	request.Header.Set("Content-Type", "application/json")
	response, err := (&http.Client{Timeout: 15 * time.Second}).Do(request)
	if err != nil {
		return err
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode >= 300 {
		return fmt.Errorf("support request failed (HTTP %d)", response.StatusCode)
	}
	return nil
}

func (a *app) openSupportForm(kind string) {
	a.supportForm = supportFormState{open: true, kind: kind}
}

func (a *app) submitSupportForm() {
	form := &a.supportForm
	if form.busy.busy() || strings.TrimSpace(form.message) == "" {
		return
	}
	form.status = ""
	kind := form.kind
	body := map[string]string{"message": strings.TrimSpace(form.message)}
	if kind == "contact" {
		if strings.TrimSpace(form.name) != "" {
			body["name"] = strings.TrimSpace(form.name)
		}
		if strings.TrimSpace(form.email) != "" {
			body["email"] = strings.TrimSpace(form.email)
		}
	}
	startTask(a, &form.busy, 20*time.Second, func(ctx context.Context) (struct{}, error) {
		return struct{}{}, postSupport(ctx, supportAPIBase(), kind, body)
	}, func(_ struct{}, err error) {
		if err != nil {
			form.status = "Could not send your message. Try again later."
			return
		}
		form.status = "Message sent. Thank you."
		form.message, form.name, form.email = "", "", ""
	})
}

func supportAPIBase() string {
	if value := strings.TrimSpace(os.Getenv("HARMONIX_API_URL")); value != "" {
		return value
	}
	return "https://harmonix-api-mqsh.onrender.com"
}

func (a *app) supportDialog(c *ui.Context) {
	form := &a.supportForm
	if !form.open {
		return
	}
	open := form.open
	sc := m3.Of(c).Scheme
	m3.Dialog(c, &open, 560, func() {
		m3.EmphasizedText(c, m3.HeadlineSmall, map[bool]string{true: "Contact support", false: "Send feedback"}[form.kind == "contact"])
		if form.kind == "contact" {
			ui.TextInputBase(c.Key("support-name"), &form.name).Placeholder("Name (optional)").Label("Name (optional)").FillWidth()
			ui.TextInputBase(c.Key("support-email"), &form.email).Placeholder("Email (optional)").Label("Email (optional)").FillWidth()
		}
		ui.TextInputBase(c.Key("support-message"), &form.message).Placeholder("Your message").Label("Your message").Multiline(true).MinHeight(120).FillWidth()
		m3.Text(c, m3.BodySmall, "Your message is stored securely and sent to Harmonix support.").TextColor(sc.OnSurfaceVariant)
		if form.status != "" {
			m3.Text(c, m3.BodySmall, form.status).TextColor(sc.OnSurfaceVariant)
		}
		ui.Row(c).Gap(8).Justify(ui.End).Children(func() {
			if m3.Button(c, m3.ButtonSpec{Label: "Cancel", Kind: m3.TextOnly, Key: "support-cancel"}).Clicked() {
				form.open = false
			}
			spec := m3.ButtonSpec{Label: "Send", Disabled: form.busy.busy() || strings.TrimSpace(form.message) == "", Key: "support-send"}
			if m3.Button(c, spec).Clicked() {
				a.submitSupportForm()
			}
		})
	})
	if !open {
		form.open = false
	}
}
