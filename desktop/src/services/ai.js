import { SaavnService } from './saavn';

const ENV_GROQ_KEY = import.meta.env?.VITE_GROQ_KEY || '';

export const AiService = {
  async generatePlaylist(prompt, settings = {}) {
    if (!prompt || !prompt.trim()) return [];

    const provider = settings.aiProvider || 'groq';
    let endpoint = 'https://api.groq.com/openai/v1/chat/completions';
    let apiKey = settings.groqKey?.trim() || ENV_GROQ_KEY;
    let model = 'llama-3.3-70b-versatile';

    if (provider === 'openrouter') {
      endpoint = 'https://openrouter.ai/api/v1/chat/completions';
      apiKey = settings.openRouterKey?.trim() || '';
      model = settings.openRouterModel || 'meta-llama/llama-3.2-3b-instruct:free';
    } else if (provider === 'nvidia') {
      endpoint = 'https://integrate.api.nvidia.com/v1/chat/completions';
      apiKey = settings.nimKey?.trim() || '';
      model = 'meta/llama-3.2-11b-vision-instruct';
    } else if (provider === 'custom') {
      endpoint = settings.customAiEndpoint?.trim() || endpoint;
      apiKey = settings.customAiKey?.trim() || '';
      model = settings.customAiModel || model;
    }

    if (!apiKey) {
      console.warn('AI API key is not configured; falling back to direct search.');
      return SaavnService.search(prompt, 12);
    }

    const systemPrompt = `You are Harmonix AI, an elite music curator specializing in Indian cinema (Telugu, Tamil, Hindi, Malayalam, Kannada) and international music.
Based on the user's natural language request, curate a tracklist of 10 to 15 songs.
Respond ONLY with a JSON array containing objects with "title" and "artist".
Do NOT write markdown, code fences, or any other explanations.
Example format:
[
  {"title": "Samayama", "artist": "Anurag Kulkarni"},
  {"title": "Naatu Naatu", "artist": "Rahul Sipligunj, Kaala Bhairava"}
]`;

    try {
      const res = await fetch(endpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${apiKey}`,
        },
        body: JSON.stringify({
          model,
          messages: [
            { role: 'system', content: systemPrompt },
            { role: 'user', content: prompt.trim() },
          ],
          temperature: 0.7,
        }),
      });

      if (!res.ok) {
        throw new Error(`AI request failed: ${res.status}`);
      }

      const data = await res.json();
      const rawText = data.choices?.[0]?.message?.content || '[]';
      const cleanJson = rawText.replace(/```json/g, '').replace(/```/g, '').trim();
      const songList = JSON.parse(cleanJson);

      // Search and resolve real playable tracks from JioSaavn
      const resolvedTracks = [];
      for (const item of songList.slice(0, 15)) {
        const query = `${item.title} ${item.artist}`;
        const searchResults = await SaavnService.search(query, 1);
        if (searchResults.length > 0) {
          resolvedTracks.push(searchResults[0]);
        }
      }

      return resolvedTracks;
    } catch (err) {
      console.warn('AI Playlist generation error:', err);
      // Fallback: search prompt directly
      return SaavnService.search(prompt, 12);
    }
  },

  async getSongInsight(track, settings = {}) {
    if (!track) return null;
    const apiKey = settings.groqKey?.trim() || ENV_GROQ_KEY;
    if (!apiKey) return null;

    const systemPrompt = `You are a musicologist and lyric analyst for Harmonix.
Analyze this song: "${track.title}" by "${track.artist}" (Album: "${track.album || ''}").
Provide a concise, beautiful breakdown with:
1. Core Theme & Meaning (2-3 sentences)
2. Cultural or Cinematic Context (1-2 sentences)
3. Musical Composition & Arrangement highlights (1-2 sentences)
Return in clean plaintext with short clear bullet points.`;

    try {
      const res = await fetch('https://api.groq.com/openai/v1/chat/completions', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${apiKey}`,
        },
        body: JSON.stringify({
          model: 'llama-3.3-70b-versatile',
          messages: [{ role: 'system', content: systemPrompt }],
          temperature: 0.6,
          max_tokens: 400,
        }),
      });

      if (!res.ok) return null;
      const data = await res.json();
      return data.choices?.[0]?.message?.content || null;
    } catch (e) {
      return null;
    }
  },
};
