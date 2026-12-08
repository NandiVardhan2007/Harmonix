package app

import (
	"context"
	"fmt"
	"strings"

	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cloudauth"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cookies"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/m3"
)

type cloudAuthUI struct {
	open               bool
	mode               string // "signin" | "signup" | "signup_otp" | "reset_request" | "reset_confirm"
	name               string
	email              string
	password           string
	confirm            string
	otp                string
	showPassword       bool
	err                string
	info               string
	agreedTerms        bool
	diagnosticsConsent bool
	pendingSignupEmail string
	pendingSession     *cloudauth.Session
}

func (u *cloudAuthUI) reset() {
	agreed, diag := u.agreedTerms, u.diagnosticsConsent
	*u = cloudAuthUI{
		agreedTerms:        agreed,
		diagnosticsConsent: diag,
	}
}

func (a *app) openCloudAuthDialog(mode string) {
	if mode == "" {
		mode = "signin"
	}
	a.cloud.ui.open = true
	a.cloud.ui.mode = mode
	a.cloud.ui.err = ""
	a.cloud.ui.info = ""
	if a.settings.CloudTermsAccepted {
		a.cloud.ui.agreedTerms = true
	}
	if a.settings.CrashReports {
		a.cloud.ui.diagnosticsConsent = true
	}
}

func (a *app) setCloudAutoSync(on bool) {
	v := on
	a.settings.CloudAutoSync = &v
	a.saveSettings()
	if on && a.cloudSignedIn() {
		a.startCloudSSE()
		a.syncCloudLibrary(false)
	} else if !on && a.cloud.sseCancel != nil {
		a.cloud.sseCancel()
		a.cloud.sseCancel = nil
	}
}

func (a *app) submitCloudSignIn() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	email := strings.TrimSpace(u.email)
	if !strings.Contains(email, "@") || len(u.password) < 6 {
		u.err = "Enter a valid email address and password (min 6 characters)."
		return
	}
	u.err, u.info = "", ""
	client := a.cloud.client
	password := u.password
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (cloudauth.Session, error) {
		return client.SignInWithPassword(ctx, email, password)
	}, func(sess cloudauth.Session, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		a.useCloudSession(sess, true)
		a.notice = "Signed in as " + sess.User.Email
	})
}

func (a *app) submitCloudSignUp() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	email := strings.TrimSpace(u.email)
	if !strings.Contains(email, "@") {
		u.err = "Please enter a valid email address."
		return
	}
	if len(u.password) < 6 {
		u.err = "Password must be at least 6 characters."
		return
	}
	if u.password != u.confirm {
		u.err = "Passwords do not match."
		return
	}
	if !u.agreedTerms {
		u.err = "Please accept the User Agreement & Privacy Policy to create an account."
		return
	}
	a.settings.CloudTermsAccepted = true
	a.settings.CrashReports = u.diagnosticsConsent
	a.saveSettings()

	u.err, u.info = "", ""
	client := a.cloud.client
	name, password := u.name, u.password
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (cloudauth.Session, error) {
		return client.SignUp(ctx, name, email, password)
	}, func(sess cloudauth.Session, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		sCopy := sess
		u.pendingSignupEmail = strings.ToLower(email)
		u.pendingSession = &sCopy
		u.otp = ""
		u.mode = "signup_otp"
		u.info = "We've sent a 6-digit verification code to " + email
	})
}

func (a *app) submitCloudVerifyOTP() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	code := strings.TrimSpace(u.otp)
	if len(code) != 6 {
		u.err = "Enter the 6-digit verification code from your inbox."
		return
	}
	email := strings.TrimSpace(u.email)
	u.err, u.info = "", ""
	client := a.cloud.client
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (struct{}, error) {
		return struct{}{}, client.VerifySignupOTP(ctx, email, code)
	}, func(_ struct{}, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		if u.pendingSession != nil && strings.EqualFold(u.pendingSignupEmail, email) {
			sess := *u.pendingSession
			a.useCloudSession(sess, true)
			a.notice = "Account verified & signed in!"
			return
		}
		u.mode = "signin"
		u.otp = ""
		u.info = "Email verified! Sign in with your password."
	})
}

func (a *app) resendCloudSignupOTP() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	email := strings.TrimSpace(u.email)
	u.err, u.info = "", ""
	client := a.cloud.client
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (struct{}, error) {
		return struct{}{}, client.ResendSignupOTP(ctx, email)
	}, func(_ struct{}, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		u.info = "A fresh 6-digit code was sent to " + email
	})
}

func (a *app) submitCloudResetRequest() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	email := strings.TrimSpace(u.email)
	if !strings.Contains(email, "@") {
		u.err = "Please enter a valid email address."
		return
	}
	u.err, u.info = "", ""
	client := a.cloud.client
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (struct{}, error) {
		return struct{}{}, client.RequestPasswordReset(ctx, email)
	}, func(_ struct{}, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		u.otp = ""
		u.password = ""
		u.confirm = ""
		u.mode = "reset_confirm"
		u.info = "We've sent a recovery code to " + cloudauth.MaskResetEmail(email)
	})
}

func (a *app) submitCloudResetConfirm() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	email := strings.TrimSpace(u.email)
	code := strings.TrimSpace(u.otp)
	if len(code) != 6 {
		u.err = "Enter the 6-digit recovery code."
		return
	}
	if len(u.password) < 6 {
		u.err = "New password must be at least 6 characters."
		return
	}
	if u.password != u.confirm {
		u.err = "Passwords do not match."
		return
	}
	u.err, u.info = "", ""
	client := a.cloud.client
	newPassword := u.password
	startTask(a, &a.cloud.authTask, cloudRequestTimeout, func(ctx context.Context) (struct{}, error) {
		return struct{}{}, client.ConfirmPasswordReset(ctx, email, code, newPassword)
	}, func(_ struct{}, err error) {
		if err != nil {
			u.err = firstLine(err.Error())
			return
		}
		u.mode = "signin"
		u.otp = ""
		u.password = ""
		u.confirm = ""
		u.info = "Password updated! Sign in with your new password."
	})
}

func (a *app) startCloudGoogleSignIn() {
	u := &a.cloud.ui
	if a.cloud.authTask.busy() {
		return
	}
	u.err = ""
	u.info = "Finish signing in with Google in the browser window that opened."
	client := a.cloud.client
	oauthURL, nonce := client.GoogleOAuthURLWithNonce()
	oauthRunner := a.cloud.googleOAuth
	startTask(a, &a.cloud.authTask, cloudOAuthTimeout, func(ctx context.Context) (cloudauth.Session, error) {
		callbackURL, err := oauthRunner(ctx, cookies.OAuthOptions{
			URL:            oauthURL,
			CallbackPrefix: cloudauth.FirebaseAuthHandlerURI,
		})
		if err != nil {
			return cloudauth.Session{}, err
		}
		idToken, err := cloudauth.ExtractIDToken(callbackURL)
		if err != nil {
			return cloudauth.Session{}, err
		}
		if err := cloudauth.VerifyIDTokenNonce(idToken, nonce); err != nil {
			return cloudauth.Session{}, err
		}
		return client.SignInWithGoogleIDToken(ctx, idToken)
	}, func(sess cloudauth.Session, err error) {
		if err != nil {
			u.info = ""
			u.err = firstLine(err.Error())
			return
		}
		a.useCloudSession(sess, true)
		a.notice = "Signed in with Google (" + sess.User.Email + ")"
	})
}

func (a *app) cloudAuthDialog(c *ui.Context) {
	u := &a.cloud.ui
	if !u.open {
		return
	}
	if u.mode == "" {
		u.mode = "signin"
	}
	sc := m3.Of(c).Scheme
	busy := a.cloud.authTask.busy()

	m3.Dialog(c, &u.open, 440, func() {
		title, subtitle, cta, stepLabel, backTarget := cloudAuthMeta(u.mode, u.email)
		ui.Row(c).FillWidth().AlignItems(ui.Center).Justify(ui.SpaceBetween).Children(func() {
			if backTarget != "" {
				if m3.IconButton(c, m3.IconButtonSpec{
					Icon: m3.IconArrowBack, Label: "Back", Key: "cloud-auth-back", Kind: m3.StandardIcon, Size: m3.Small40,
				}).Clicked() {
					u.mode = backTarget
					u.err = ""
					u.info = ""
				}
			} else {
				ui.Box(c).Size(36, 36)
			}
			ui.Box(c).Size(44, 44).Radius(m3.Full).Background(ui.RGBA(232, 74, 57, 28)).
				Border(1, ui.RGBA(232, 74, 57, 90)).Center().Children(func() {
				ui.Icon(c, m3.IconCloud).FontSize(22).TextColor(ui.RGB(232, 74, 57))
			})
			if stepLabel != "" {
				m3.Text(c, m3.LabelSmall, stepLabel).TextColor(sc.OnSurfaceVariant)
			} else {
				ui.Box(c).Size(36, 36)
			}
		})

		ui.Column(c).FillWidth().AlignItems(ui.Center).Gap(4).Children(func() {
			m3.EmphasizedText(c, m3.HeadlineSmall, title).TextAlign(ui.Center).TextColor(sc.OnSurface)
			m3.Text(c, m3.BodyMedium, subtitle).TextAlign(ui.Center).TextColor(sc.OnSurfaceVariant)
		})

		onSubmit := func() {
			switch u.mode {
			case "signin":
				a.submitCloudSignIn()
			case "signup":
				a.submitCloudSignUp()
			case "signup_otp":
				a.submitCloudVerifyOTP()
			case "reset_request":
				a.submitCloudResetRequest()
			case "reset_confirm":
				a.submitCloudResetConfirm()
			}
		}

		ui.Column(c).FillWidth().Gap(10).Children(func() {
			switch u.mode {
			case "signin":
				cloudInputField(c, "cloud-email", "Email address", &u.email, false, false, onSubmit)
				cloudInputField(c, "cloud-pass", "Password", &u.password, !u.showPassword, false, onSubmit)
				ui.Row(c).FillWidth().Justify(ui.SpaceBetween).AlignItems(ui.Center).Children(func() {
					cloudToggleCheck(c, "show-pass-signin", "Show password", &u.showPassword)
					if m3.Button(c, m3.ButtonSpec{Label: "Forgot password?", Kind: m3.TextOnly, Size: m3.ExtraSmall32, Key: "cloud-forgot"}).Clicked() {
						u.mode = "reset_request"
						u.err, u.info = "", ""
					}
				})

			case "signup":
				cloudInputField(c, "cloud-name", "Display name (optional)", &u.name, false, false, onSubmit)
				cloudInputField(c, "cloud-email", "Email address", &u.email, false, false, onSubmit)
				cloudInputField(c, "cloud-pass", "Password (min 6 characters)", &u.password, !u.showPassword, false, onSubmit)
				cloudInputField(c, "cloud-confirm", "Confirm password", &u.confirm, !u.showPassword, false, onSubmit)
				cloudToggleCheck(c, "cloud-terms", "I agree to the User Agreement & Privacy Policy for cross-device library sync.", &u.agreedTerms)
				cloudToggleCheck(c, "cloud-diag", "Share anonymous crash & diagnostics logs to help improve Harmonix.", &u.diagnosticsConsent)

			case "signup_otp":
				cloudInputField(c, "cloud-otp", "6-digit verification code", &u.otp, false, true, onSubmit)
				ui.Row(c).FillWidth().Justify(ui.SpaceBetween).AlignItems(ui.Center).Children(func() {
					m3.Text(c, m3.BodySmall, "Didn't receive a code?").TextColor(sc.OnSurfaceVariant)
					if m3.Button(c, m3.ButtonSpec{Label: "Resend", Kind: m3.TextOnly, Size: m3.ExtraSmall32, Disabled: busy, Key: "cloud-resend-otp"}).Clicked() {
						a.resendCloudSignupOTP()
					}
				})

			case "reset_request":
				cloudInputField(c, "cloud-email", "Account email address", &u.email, false, false, onSubmit)

			case "reset_confirm":
				cloudInputField(c, "cloud-otp", "6-digit recovery code", &u.otp, false, true, onSubmit)
				cloudInputField(c, "cloud-pass", "New password (min 6 characters)", &u.password, !u.showPassword, false, onSubmit)
				cloudInputField(c, "cloud-confirm", "Confirm new password", &u.confirm, !u.showPassword, false, onSubmit)
				ui.Row(c).FillWidth().Justify(ui.SpaceBetween).AlignItems(ui.Center).Children(func() {
					cloudToggleCheck(c, "show-pass-reset", "Show password", &u.showPassword)
					if m3.Button(c, m3.ButtonSpec{Label: "Resend", Kind: m3.TextOnly, Size: m3.ExtraSmall32, Disabled: busy, Key: "cloud-resend-reset"}).Clicked() {
						a.submitCloudResetRequest()
					}
				})
			}
		})

		if u.info != "" {
			ui.Column(c).FillWidth().Padding(10, 12).Radius(m3.Medium).Background(sc.PrimaryContainer.Alpha(0.35)).Children(func() {
				m3.Text(c, m3.BodySmall, u.info).TextColor(sc.OnSurface).MaxLines(3)
			})
		}
		if u.err != "" {
			ui.Column(c).FillWidth().Padding(10, 12).Radius(m3.Medium).Background(sc.ErrorContainer.Alpha(0.6)).Children(func() {
				m3.Text(c, m3.BodySmall, u.err).TextColor(sc.Error).MaxLines(4)
			})
		}

		ui.Column(c).FillWidth().Gap(8).Children(func() {
			if m3.Button(c, m3.ButtonSpec{Label: cta, Size: m3.Medium56, Disabled: busy, Key: "cloud-auth-submit"}).FillWidth().Clicked() {
				onSubmit()
			}
			if u.mode == "signin" || u.mode == "signup" {
				googleButton(c, "Continue with Google", busy, "cloud-google-btn", a.startCloudGoogleSignIn)
			}
		})

		ui.Row(c).FillWidth().Justify(ui.SpaceBetween).AlignItems(ui.Center).Children(func() {
			switch u.mode {
			case "signin":
				if m3.Button(c, m3.ButtonSpec{Label: "Create account", Kind: m3.TextOnly, Size: m3.Small40, Key: "cloud-go-signup"}).Clicked() {
					u.mode = "signup"
					u.err, u.info = "", ""
				}
			case "signup":
				if m3.Button(c, m3.ButtonSpec{Label: "Already have an account? Sign in", Kind: m3.TextOnly, Size: m3.Small40, Key: "cloud-go-signin"}).Clicked() {
					u.mode = "signin"
					u.err, u.info = "", ""
				}
			default:
				ui.Spacer(c)
			}
			if busy {
				m3.LoadingIndicator(c, 28, false)
			}
			if m3.Button(c, m3.ButtonSpec{Label: "Close", Kind: m3.TextOnly, Size: m3.Small40, Key: "cloud-auth-close"}).Clicked() {
				u.open = false
			}
		})
	})
}

func (a *app) cloudAccountCard(c *ui.Context) {
	sc := m3.Of(c).Scheme
	a.settingsCard(c, "Harmonix Cloud", m3.IconCloud, func() {
		if a.cloudSignedIn() {
			sess := a.cloud.session
			name := sess.User.DisplayName
			if name == "" {
				name = sess.User.Email
			}
			ui.Row(c).Gap(16).AlignItems(ui.Center).Children(func() {
				a.avatar(c, name, sess.User.PhotoURL, 128, 48)
				ui.Column(c).Gap(2).Grow(1).MinWidth(0).Children(func() {
					m3.EmphasizedText(c, m3.TitleMedium, name).SingleLine()
					if sess.User.Email != "" {
						m3.Text(c, m3.BodyMedium, sess.User.Email).SingleLine().TextColor(sc.OnSurfaceVariant)
					}
					status := fmt.Sprintf("%d liked songs · %d playlists", len(a.cloud.likes), len(a.cloud.playlists))
					if !a.cloud.lastSyncAt.IsZero() {
						status += " · synced " + a.cloud.lastSyncAt.Format("15:04")
					}
					m3.Text(c, m3.BodySmall, status).SingleLine().TextColor(sc.OnSurfaceVariant)
				})
				syncLabel := "Sync now"
				if a.cloud.syncTask.busy() {
					syncLabel = "Syncing…"
				}
				if m3.Button(c, m3.ButtonSpec{
					Label: syncLabel, Icon: m3.IconRefresh, Kind: m3.Tonal, Size: m3.Small40,
					Disabled: a.cloud.syncTask.busy(), Key: "cloud-sync-now",
				}).Clicked() {
					a.syncCloudLibrary(true)
				}
				if m3.Button(c, m3.ButtonSpec{Label: "Sign out", Icon: m3.IconLogout, Kind: m3.Outlined, Size: m3.Small40, Key: "cloud-sign-out"}).Clicked() {
					a.cloudSignOut()
				}
			})
			ui.Row(c).Gap(16).AlignItems(ui.Center).Children(func() {
				settingLabel(c, "Auto-sync across devices", "Keep liked songs and playlists consistent across mobile and desktop.").Grow(1)
				on := a.cloudAutoSyncEnabled()
				if m3.Switch(c, &on, "Auto-sync across devices").Changed() {
					a.setCloudAutoSync(on)
				}
			})
			if a.cloud.syncErr != "" {
				m3.Text(c, m3.BodySmall, a.cloud.syncErr).TextColor(sc.Error).MaxLines(3)
			}
			return
		}

		ui.Row(c).Gap(16).AlignItems(ui.Center).Wrap().Children(func() {
			settingLabel(c, "Not signed in to Harmonix Cloud", "Sign in with Email/OTP or Google to keep the exact same liked songs and playlists across phone and desktop.").Grow(1)
			ui.Row(c).Gap(8).AlignItems(ui.Center).Children(func() {
				if m3.Button(c, m3.ButtonSpec{Label: "Sign in", Icon: m3.IconLogin, Size: m3.Small40, Key: "cloud-open-signin"}).Clicked() {
					a.openCloudAuthDialog("signin")
				}
			})
		})
	})
}

func cloudAuthMeta(mode, email string) (title, subtitle, cta, stepLabel, backTarget string) {
	switch mode {
	case "signup":
		return "Create your account", "Sync liked songs and playlists everywhere.", "Create account", "Step 1 of 2", "signin"
	case "signup_otp":
		target := strings.TrimSpace(email)
		if target == "" {
			target = "your email"
		}
		return "Verify your email", "We've sent a 6-digit code to " + target, "Verify email", "Step 2 of 2", "signup"
	case "reset_request":
		return "Reset password", "Enter your email to receive a 6-digit recovery code.", "Send recovery code", "Step 1 of 2", "signin"
	case "reset_confirm":
		return "Set new password", "We've sent a code to " + cloudauth.MaskResetEmail(email), "Update password", "Step 2 of 2", "reset_request"
	default:
		return "Welcome to Harmonix", "Sign in to sync your likes, playlists, and library across Mobile and Desktop.", "Sign in", "", ""
	}
}

func cloudInputField(c *ui.Context, key, placeholder string, value *string, password, autoFocus bool, onSubmit func()) {
	sc := m3.Of(c).Scheme
	box := ui.Column(c.Key(key+"-box")).FillWidth().Padding(10, 14).Radius(m3.Large).
		Background(sc.SurfaceContainerHighest).Border(1, sc.OutlineVariant.Alpha(0.3))
	if box.FocusWithin() {
		box.Border(2, sc.Primary)
	}
	box.Children(func() {
		in := ui.TextInputBase(c.Key(key), value).FillWidth().Height(24).
			Placeholder(placeholder).Label(placeholder).TextColor(sc.OnSurface).FontSize(14).
			OnSubmit(onSubmit)
		if password {
			in.Password()
		}
		if autoFocus {
			in.AutoFocus()
		}
	})
}

func cloudToggleCheck(c *ui.Context, key, label string, checked *bool) {
	sc := m3.Of(c).Scheme
	row := ui.ButtonBase(c.Key(key))
	row.Gap(8).Padding(4, 2).Radius(m3.Medium).AlignItems(ui.Center).Cursor(ui.CursorPointer).Label(label)
	row.Children(func() {
		if *checked {
			ui.Icon(c, m3.IconCheckBox).FontSize(20).TextColor(sc.Primary).Shrink(0)
		} else {
			ui.Icon(c, m3.IconCheckBoxBlank).FontSize(20).TextColor(sc.OnSurfaceVariant).Shrink(0)
		}
		m3.Text(c, m3.BodySmall, label).TextColor(sc.OnSurfaceVariant)
	})
	if row.Clicked() {
		*checked = !*checked
	}
}

func googleButton(c *ui.Context, label string, disabled bool, key string, onClick func()) {
	sc := m3.Of(c).Scheme
	btn := ui.ButtonBase(c.Key(key))
	btn.FillWidth().Height(46).Radius(m3.Large).PaddingX(16).Gap(10).Center().
		Cursor(ui.CursorPointer).Disabled(disabled).Label(label).
		Background(m3.StateFill(sc.SurfaceContainerHigh, sc.OnSurface, btn.Hovered(), btn.Pressed(), btn.FocusVisible())).
		Border(1, sc.OutlineVariant.Alpha(0.5))
	btn.Children(func() {
		ui.Box(c).Size(18, 18).Shrink(0).Children(func() {
			ui.Icon(c, m3.IconGoogleBlue).FontSize(18).TextColor(ui.RGB(0x42, 0x85, 0xF4)).Absolute().Left(0).Top(0)
			ui.Icon(c, m3.IconGoogleGreen).FontSize(18).TextColor(ui.RGB(0x34, 0xA8, 0x53)).Absolute().Left(0).Top(0)
			ui.Icon(c, m3.IconGoogleYellow).FontSize(18).TextColor(ui.RGB(0xFB, 0xBC, 0x05)).Absolute().Left(0).Top(0)
			ui.Icon(c, m3.IconGoogleRed).FontSize(18).TextColor(ui.RGB(0xEA, 0x43, 0x35)).Absolute().Left(0).Top(0)
		})
		m3.EmphasizedText(c, m3.LabelLarge, label).TextColor(sc.OnSurface)
	})
	if btn.Clicked() {
		onClick()
	}
}
