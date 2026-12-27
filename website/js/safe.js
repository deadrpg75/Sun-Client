// "Is it safe?": a panel over the page, opened by its links or by #safe in the address.
const box = document.getElementById('safe');
const open = () => { if (!box.open) { box.showModal(); box.scrollTop = 0; } };
document.querySelectorAll('[data-safe]').forEach(a => a.addEventListener('click', e => { e.preventDefault(); open(); }));
document.getElementById('safeClose').addEventListener('click', () => box.close());
box.addEventListener('click', e => { if (e.target === box) box.close(); });          // a click beside the card
box.addEventListener('close', () => { if (location.hash === '#safe') history.replaceState(null, '', location.pathname + location.search); });
const fromAddress = () => { if (location.hash === '#safe') open(); };
addEventListener('hashchange', fromAddress);
fromAddress();
