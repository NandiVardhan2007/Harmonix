const ITC_MAP = {
  te: 'te-t-i0-und', // Telugu
  hi: 'hi-t-i0-und', // Hindi
  ta: 'ta-t-i0-und', // Tamil
  kn: 'kn-t-i0-und', // Kannada
  ml: 'ml-t-i0-und', // Malayalam
  bn: 'bn-t-i0-und', // Bengali
  pa: 'pa-t-i0-und', // Punjabi
  gu: 'gu-t-i0-und', // Gujarati
  mr: 'mr-t-i0-und', // Marathi
};

export const SUPPORTED_LANGUAGES = [
  { code: 'original', name: 'Original Lyrics', native: 'Original' },
  { code: 'en', name: 'English Latin', native: 'English (Romanized)' },
  { code: 'te', name: 'Telugu', native: 'తెలుగు' },
  { code: 'hi', name: 'Hindi', native: 'हिन्दी' },
  { code: 'ta', name: 'Tamil', native: 'தமிழ்' },
  { code: 'kn', name: 'Kannada', native: 'ಕನ್ನಡ' },
  { code: 'ml', name: 'Malayalam', native: 'മലയാളം' },
  { code: 'bn', name: 'Bengali', native: 'বাংলা' },
  { code: 'mr', name: 'Marathi', native: 'मराठी' },
  { code: 'gu', name: 'Gujarati', native: 'ગુજરાતી' },
  { code: 'pa', name: 'Punjabi', native: 'ਪੰਜਾਬੀ' },
  { code: 'es', name: 'Spanish', native: 'Español' },
  { code: 'fr', name: 'French', native: 'Français' },
  { code: 'de', name: 'German', native: 'Deutsch' },
  { code: 'ja', name: 'Japanese', native: '日本語' },
  { code: 'ko', name: 'Korean', native: '한국어' },
  { code: 'zh', name: 'Chinese', native: '中文' },
  { code: 'ar', name: 'Arabic', native: 'العربية' },
  { code: 'pt', name: 'Portuguese', native: 'Português' },
  { code: 'it', name: 'Italian', native: 'Italiano' },
  { code: 'ru', name: 'Russian', native: 'Русский' },
];

export const TranslatorService = {
  cache: new Map(),

  async transliterate(text, targetLang = 'te') {
    if (!text || !text.trim() || targetLang === 'original') return text;
    const trimmed = text.trim();
    const cacheKey = `${targetLang}::${trimmed}`.toLowerCase();

    if (this.cache.has(cacheKey)) {
      return this.cache.get(cacheKey);
    }

    // 1. Google Translate Chrome-extension client (provides translation and romanization)
    let romanizedStr = null;
    let translatedStr = null;
    try {
      const gUrl = `https://translate.googleapis.com/translate_a/single?client=dict-chrome-ex&sl=auto&tl=${targetLang}&dt=t&dt=rm&q=${encodeURIComponent(trimmed)}`;
      const gRes = await fetch(gUrl);
      if (gRes.ok) {
        const data = await gRes.json();
        const list = data[0];
        if (Array.isArray(list)) {
          let transBuf = '';
          let romBuf = '';
          for (const seg of list) {
            if (Array.isArray(seg)) {
              if (seg[0]) transBuf += seg[0];
              if (seg[3]) romBuf += seg[3];
            }
          }
          translatedStr = transBuf.trim() || null;
          romanizedStr = romBuf.trim() || null;
        }
      }
    } catch (e) {}

    // 2. English Latin romanization request
    if (targetLang === 'en') {
      const out = romanizedStr || translatedStr || trimmed;
      this.cache.set(cacheKey, out);
      return out;
    }

    // 3. Indic languages via Google Input Tools with the phonetic Latin representation
    const itcCode = ITC_MAP[targetLang];
    if (itcCode) {
      try {
        const phoneticSource = romanizedStr || trimmed;
        const itcUrl = `https://inputtools.google.com/request?text=${encodeURIComponent(phoneticSource)}&itc=${itcCode}&num=1`;
        const itcRes = await fetch(itcUrl);
        if (itcRes.ok) {
          const itcData = await itcRes.json();
          if (Array.isArray(itcData) && itcData[0] === 'SUCCESS' && Array.isArray(itcData[1])) {
            const words = [];
            for (const item of itcData[1]) {
              if (Array.isArray(item)) {
                if (Array.isArray(item[1]) && item[1].length > 0) {
                  words.push(item[1][0]);
                } else if (item[0]) {
                  words.push(item[0]);
                }
              }
            }
            const result = words.join(' ').trim();
            if (result && result.toLowerCase() !== trimmed.toLowerCase()) {
              this.cache.set(cacheKey, result);
              return result;
            }
          }
        }
      } catch (e) {}
    }

    // 4. Fallback to translated string or original
    const fallback = translatedStr || trimmed;
    this.cache.set(cacheKey, fallback);
    return fallback;
  },
};
