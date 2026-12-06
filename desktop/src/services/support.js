const API_BASE = (import.meta.env?.VITE_HARMONIX_API_URL || '').replace(/\/$/, '');

async function submit(path, body) {
  if (!API_BASE) throw new Error('Harmonix support is not configured in this build.');
  const response = await fetch(`${API_BASE}/api/v1/${path}`, {
    method: 'POST', headers: { 'content-type': 'application/json', accept: 'application/json' }, body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(response.status === 429 ? 'Too many support requests. Try again later.' : 'Could not send your message. Try again later.');
  return response.json();
}

export const supportService = {
  feedback(message) { return submit('feedback', { message }); },
  contact(name, email, message) { return submit('contact', { name, email, message }); },
  crash(report) { return submit('crash-reports', { diagnosticsSharingEnabled: true, report }); },
};
