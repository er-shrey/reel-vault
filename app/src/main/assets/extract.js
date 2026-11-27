// Runs inside the reel page (logged-out WebView). Finds the public media
// object for one shortcode in the page's embedded JSON and returns a flat
// summary. Returns null until the data is present.
(function (shortcode) {
  function walk(node, seen, out) {
    if (!node || typeof node !== 'object' || seen.has(node)) return;
    seen.add(node);
    if (node.code === shortcode && (node.video_versions || node.image_versions2 || node.caption || node.user)) {
      out.push(node);
    }
    for (var k in node) {
      if (Object.prototype.hasOwnProperty.call(node, k)) walk(node[k], seen, out);
    }
  }
  function score(n) {
    return (n.video_versions ? 4 : 0) + (n.caption ? 2 : 0) + (n.user ? 1 : 0);
  }
  var found = [];
  var scripts = document.querySelectorAll('script[type="application/json"]');
  for (var i = 0; i < scripts.length; i++) {
    var t = scripts[i].textContent;
    if (t.indexOf(shortcode) < 0) continue;
    try { walk(JSON.parse(t), new Set(), found); } catch (e) {}
  }
  var meta = function (p) {
    var m = document.querySelector('meta[property="' + p + '"]');
    return m ? m.content : null;
  };
  var media = found.sort(function (a, b) { return score(b) - score(a); })[0] || null;
  var ogUrl = meta('og:url');
  if (!media && !ogUrl) return null;

  var r = { source: media ? 'json' : 'og' };
  if (media) {
    var u = media.user || media.owner || {};
    r.username = u.username || null;
    r.fullName = u.full_name || null;
    r.profilePicUrl = u.profile_pic_url || null;
    r.caption = media.caption && media.caption.text ? media.caption.text : null;
    var vv = media.video_versions || [];
    vv = vv.slice().sort(function (a, b) { return (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0); });
    r.videoUrl = vv.length ? vv[0].url : null;
    r.width = media.original_width || (vv[0] && vv[0].width) || null;
    r.height = media.original_height || (vv[0] && vv[0].height) || null;
    r.durationSec = media.video_duration || null;
    var iv = media.image_versions2 && media.image_versions2.candidates;
    r.thumbnailUrl = iv && iv.length ? iv[0].url : meta('og:image');
    var ca = media.clips_metadata || {};
    var music = media.music_info || ca.music_info;
    var mi = music && (music.music_asset_info || music);
    var os = media.original_sound_info || ca.original_sound_info;
    if (mi && (mi.title || mi.song_name)) {
      r.audioTitle = mi.title || mi.song_name;
      r.audioArtist = mi.display_artist || mi.artist_name || null;
      r.audioId = mi.audio_cluster_id || mi.audio_asset_id || null;
    } else if (os) {
      r.audioTitle = os.original_audio_title || null;
      r.audioArtist = os.ig_artist && os.ig_artist.username || null;
      r.audioId = os.audio_asset_id || null;
    }
    r.takenAt = media.taken_at || null;
  } else {
    // Fallback: Open Graph tags only. og:url is /<username>/reel/<code>/
    var m = /instagram\.com\/([^\/]+)\/reel\//.exec(ogUrl || '');
    r.username = m ? m[1] : null;
    var d = meta('og:title') || '';
    var q = d.indexOf(': "');
    r.caption = q >= 0 ? d.slice(q + 3).replace(/"$/, '') : null;
    r.thumbnailUrl = meta('og:image');
  }
  return JSON.stringify(r);
})
