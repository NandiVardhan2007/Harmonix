function createBrevoService({ apiKey = process.env.BREVO_API_KEY, supportInbox = process.env.SUPPORT_INBOX || 'harmonixapplication@gmail.com', senderEmail = process.env.BREVO_SENDER_EMAIL || process.env.SUPPORT_INBOX || 'harmonixapplication@gmail.com', fetchImpl = fetch } = {}) {
  return {
    async notifySupport(record) {
      if (!apiKey || !supportInbox) return false;
      const kind = String(record.kind || 'support').slice(0, 32);
      const id = String(record.id || '').slice(0, 80);
      const details = JSON.stringify(record, null, 2).slice(0, 20_000);
      const response = await fetchImpl('https://api.brevo.com/v3/smtp/email', {
        method: 'POST',
        headers: { 'api-key': apiKey, 'content-type': 'application/json', accept: 'application/json' },
        body: JSON.stringify({
          sender: { name: 'Harmonix Support', email: senderEmail },
          to: [{ email: supportInbox }],
          subject: `Harmonix ${kind} submission${id ? ` ${id}` : ''}`,
          textContent: details,
        }),
        signal: typeof AbortSignal?.timeout === 'function' ? AbortSignal.timeout(10_000) : undefined,
      });
      if (!response.ok) throw new Error('Brevo notification failed');
      return true;
    },
  };
}

module.exports = { createBrevoService };
