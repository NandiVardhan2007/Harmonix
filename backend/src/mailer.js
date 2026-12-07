import nodemailer from 'nodemailer';
import { config } from './config.js';

let transporter = null;

function getTransporter() {
  if (transporter) return transporter;
  if (!config.smtpHost || !config.smtpUser || !config.smtpPass) {
    return null;
  }
  transporter = nodemailer.createTransport({
    host: config.smtpHost,
    port: config.smtpPort,
    secure: config.smtpSecure,
    auth: {
      user: config.smtpUser,
      pass: config.smtpPass,
    },
  });
  return transporter;
}

/**
 * Sends a 6-digit verification or password-reset OTP email via SMTP (nodemailer)
 * or Resend API. In non-production mode without mail credentials, logs the OTP
 * to stdout so local development and testing still work.
 */
export async function sendOtpEmail({ to, code, purpose }) {
  const isRecovery = purpose === 'recovery';
  const subject = isRecovery
    ? 'Harmonix Password Reset Code'
    : 'Verify your Harmonix Email';
  const actionLabel = isRecovery ? 'reset your password' : 'verify your email address';

  const text = [
    `Your Harmonix verification code is: ${code}`,
    '',
    `Use this 6-digit code to ${actionLabel}. It expires in 10 minutes.`,
    'If you did not request this, you can safely ignore this email.',
  ].join('\n');

  const html = `
    <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; max-width: 480px; margin: 0 auto; padding: 24px; background: #0f0f13; color: #f4f4f6; border-radius: 16px;">
      <h2 style="margin: 0 0 12px; font-size: 20px; color: #ffffff;">${subject}</h2>
      <p style="margin: 0 0 20px; font-size: 14px; color: #b4b4c0; line-height: 1.5;">
        Enter the following 6-digit code in Harmonix to ${actionLabel}. This code expires in 10 minutes.
      </p>
      <div style="background: #1a1a22; border: 1px solid #2e2e3a; border-radius: 12px; padding: 18px; text-align: center; letter-spacing: 8px; font-size: 30px; font-weight: 700; color: #ffffff;">
        ${code}
      </div>
      <p style="margin: 20px 0 0; font-size: 12px; color: #7e7e8f;">
        If you didn't request this code, you can safely ignore this email.
      </p>
    </div>
  `.trim();

  const smtp = getTransporter();
  if (smtp) {
    await smtp.sendMail({
      from: config.smtpFrom,
      to,
      subject,
      text,
      html,
    });
    return { delivered: true, provider: 'smtp' };
  }

  if (config.resendApiKey) {
    const resp = await fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${config.resendApiKey}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        from: config.smtpFrom,
        to: [to],
        subject,
        text,
        html,
      }),
    });
    if (!resp.ok) {
      const errText = await resp.text().catch(() => '');
      throw new Error(`Email provider error (${resp.status}): ${errText}`);
    }
    return { delivered: true, provider: 'resend' };
  }

  if (config.nodeEnv !== 'production') {
    console.log(`[mailer] DEV OTP (${purpose}) for ${to}: ${code}`);
    return { delivered: true, provider: 'console-dev' };
  }

  throw new Error('Email service not configured (set SMTP_HOST/SMTP_USER/SMTP_PASS or RESEND_API_KEY)');
}
