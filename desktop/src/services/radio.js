export const FM_STATIONS = [
  {
    name: 'Radio Mirchi',
    freq: 98.3,
    city: 'Hyderabad / Mumbai',
    genre: 'Top Hits & Bollywood/Tollywood',
    streamUrl: 'https://stream.zeno.fm/4wt8cv2608quv',
  },
  {
    name: 'Red FM',
    freq: 93.5,
    city: 'Bajaate Raho',
    genre: 'Superhits & Entertainment',
    streamUrl: 'https://stream.zeno.fm/f3wvbbq8t2zuv',
  },
  {
    name: 'Radio City',
    freq: 91.1,
    city: 'India',
    genre: 'Classic & Pop Hits',
    streamUrl: 'https://stream.zeno.fm/839446u1v7zuv',
  },
  {
    name: 'Big FM',
    freq: 92.7,
    city: 'Dhun Badal Ke Toh Dekho',
    genre: 'Retro & Melodies',
    streamUrl: 'https://stream.zeno.fm/7k9d4zpvv7zuv',
  },
  {
    name: 'AIR FM Rainbow',
    freq: 100.1,
    city: 'All India Radio',
    genre: 'National & Regional Music',
    streamUrl: 'https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8',
  },
  {
    name: 'Fever FM',
    freq: 104.0,
    city: 'Delhi / Bengaluru',
    genre: 'Youth Beats & EDM',
    streamUrl: 'https://stream.zeno.fm/90v061u1v7zuv',
  },
  {
    name: 'AIR FM Gold',
    freq: 106.4,
    city: 'All India Radio',
    genre: 'Golden Era Melodies & News',
    streamUrl: 'https://air.pc.cdn.bitgravity.com/air/live/pbaudio002/playlist.m3u8',
  },
  {
    name: 'BBC World Service',
    freq: 90.3,
    city: 'Global',
    genre: 'International News & Music',
    streamUrl: 'https://stream.live.vc.bbcmedia.co.uk/bbc_world_service',
  },
];

export const FmRadioService = {
  getStations() {
    return FM_STATIONS;
  },

  getClosestStation(frequency) {
    let closest = FM_STATIONS[0];
    let minDiff = Math.abs(frequency - closest.freq);
    for (const s of FM_STATIONS) {
      const diff = Math.abs(frequency - s.freq);
      if (diff < minDiff) {
        minDiff = diff;
        closest = s;
      }
    }
    return minDiff <= 0.4 ? closest : null;
  },
};
