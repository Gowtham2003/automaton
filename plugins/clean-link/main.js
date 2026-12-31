const { url } = atm.context.trigger;

// Names of parameters that only say where you came from
const TRACKING = /^(utm_\w+|fbclid|gclid|gclsrc|dclid|msclkid|twclid|yclid|mc_cid|mc_eid|igshid|igsh|ref_src|ref_url|_hsenc|_hsmi)$/i;

function clean(link) {
  const [, address, query, hash = ''] = link.match(/^([^?#]*)(?:\?([^#]*))?(#.*)?$/);
  if (query === undefined) return link;
  // "si" tracks who shared a video or song, but other sites may need it
  const host = address.replace(/^https?:\/\//i, '').split('/')[0].toLowerCase();
  const hasSi = /(^|\.)(youtube\.com|youtu\.be|spotify\.com)$/.test(host);
  const kept = query.split('&').filter(part => {
    const name = part.split('=')[0];
    return part !== '' && !TRACKING.test(name) && !(hasSi && name === 'si');
  });
  return address + (kept.length ? `?${kept.join('&')}` : '') + hash;
}

if (!url) {
  atm.notify.toast('Share a link to this');
} else {
  const result = clean(url);
  atm.clipboard.copy(result);
  console.log(result);
  atm.notify.toast(result === url ? 'Copied. There was nothing to remove' : 'Copied the clean link');
}
