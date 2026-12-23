'use strict';
const $ = id => document.getElementById(id);
const money = paise => new Intl.NumberFormat('en-IN', {style:'currency', currency:'INR'}).format(paise / 100);
let signup = false, owner = '', cursor, payment, sending = false;
function notice(message = '', error = false) {
  $('notice').hidden = !message;
  $('notice').textContent = message;
  $('notice').className = error ? 'error' : '';
  if (message) $('notice').scrollIntoView({block:'nearest'});
}
function guest() {
  owner = '';
  $('member').hidden = $('logout').hidden = true;
  $('guest').hidden = false;
  $('items').replaceChildren();
  $('transfer').reset();
  $('balance').textContent = $('owner').textContent = '';
}
async function api(path, body, headers = {}) {
  const options = {headers, cache:'no-store'};
  if (body !== undefined) {
    const csrf = await api('/csrf');
    headers[csrf.header] = csrf.token;
    options.method = 'POST';
    if (body instanceof URLSearchParams) options.body = body;
    else {
      headers['Content-Type'] = 'application/json';
      options.body = JSON.stringify(body);
    }
  }
  const response = await fetch('/api' + path, options);
  if (response.status === 204) return;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (response.status === 401 && path !== '/login') guest();
    const message = response.status === 401 ? (path === '/login' ? 'Check your handle and password.' : 'Please sign in again.')
      : response.status === 403 ? 'Session changed. Refresh and sign in again.' : data.error || 'Request failed. Try again.';
    throw Object.assign(new Error(message), {status:response.status});
  }
  return data;
}
function entry(row) {
  const received = row.recipient === owner;
  const el = document.createElement('div');
  el.className = 'entry';
  const details = document.createElement('div');
  const title = document.createElement('b');
  title.textContent = received ? 'From @' + row.sender : 'To @' + row.recipient;
  const meta = document.createElement('span');
  meta.textContent = '#' + row.id + ' · ' + new Date(row.createdAt).toLocaleString('en-IN', {dateStyle:'medium', timeStyle:'short'});
  details.append(title, meta);
  const value = document.createElement('strong');
  value.textContent = (received ? '+' : '−') + money(row.amountPaise);
  if (received) value.className = 'plus';
  el.append(details, value);
  return el;
}
async function load(older = false) {
  const data = await api('/wallet' + (older ? '?before=' + cursor : ''));
  if (owner && owner !== data.handle) {
    location.reload();
    return;
  }
  owner = data.handle;
  $('guest').hidden = true;
  $('member').hidden = $('logout').hidden = false;
  $('owner').textContent = '@' + owner;
  $('balance').textContent = money(data.balancePaise);
  if (!older) $('items').replaceChildren();
  if (!older && !data.activity.length) {
    const text = document.createElement('p');
    text.textContent = 'Your transfers will appear here.';
    $('items').append(text);
  }
  data.activity.forEach(row => $('items').append(entry(row)));
  cursor = data.activity.at(-1)?.id;
  $('more').hidden = !data.hasMore;
  const saved = sessionStorage.getItem('pending:' + owner);
  if (saved && !older && !sending) {
    const last = JSON.parse(saved);
    $('recipient').value = last.recipient;
    $('amount').value = last.amount;
    notice('A previous transfer was interrupted. Review activity or retry these details with the same request ID.', true);
  }
}
$('toggle').onclick = () => {
  signup = !signup;
  $('heading').textContent = signup ? 'Create a demo wallet' : 'Sign in';
  $('submitAuth').textContent = signup ? 'Create wallet →' : 'Sign in →';
  $('password').autocomplete = signup ? 'new-password' : 'current-password';
  $('toggle').textContent = signup ? 'Already registered? Sign in' : 'Create a demo wallet';
  notice();
};
$('account').onsubmit = async event => {
  event.preventDefault();
  const username = $('user').value.trim().toLowerCase(), password = $('password').value;
  $('submitAuth').disabled = $('toggle').disabled = true;
  try {
    notice();
    if (signup) await api('/register', {handle:username, password});
    await api('/login', new URLSearchParams({username, password}));
    $('account').reset();
    if (signup) $('toggle').onclick();
    await load();
  } catch (e) { notice(e.message, true); }
  finally { $('submitAuth').disabled = $('toggle').disabled = false; }
};
$('logout').onclick = async () => {
  try { await api('/logout', {}); guest(); notice('Signed out.'); }
  catch (e) { notice(e.message, true); }
};
$('transfer').onsubmit = event => {
  event.preventDefault();
  const recipient = $('recipient').value.trim().toLowerCase();
  const raw = $('amount').value;
  const [whole, part = ''] = raw.split('.');
  const paise = Number(whole) * 100 + Number(part.padEnd(2, '0'));
  if (paise < 1 || paise > 100000000) return notice('Send between ₹0.01 and ₹10,00,000.', true);
  if (recipient === owner) return notice('Choose another wallet.', true);
  const amount = (paise / 100).toFixed(2);
  const saved = JSON.parse(sessionStorage.getItem('pending:' + owner) || 'null');
  if (saved && (saved.recipient !== recipient || saved.amount !== amount)) {
    if (!window.confirm('A previous transfer may have succeeded. Check activity first. Discard its retry ID and start a different transfer?')) return;
  }
  payment = saved && saved.recipient === recipient && saved.amount === amount
    ? saved : {recipient, amount, key:crypto.randomUUID()};
  $('summary').textContent = 'Send ' + money(paise) + ' to @' + recipient + ' from @' + owner + '?';
  $('confirmBox').showModal();
};
$('cancel').onclick = () => $('confirmBox').close();
$('confirmBox').oncancel = event => { if (sending) event.preventDefault(); };
$('send').onclick = async () => {
  if (sending) return;
  sending = $('send').disabled = $('cancel').disabled = true;
  const {recipient, amount, key} = payment;
  const storageKey = 'pending:' + owner;
  let result;
  try {
    sessionStorage.setItem(storageKey, JSON.stringify(payment));
    result = await api('/transfers', {recipient, amount}, {'Idempotency-Key':key, 'X-Wallet':owner});
    sessionStorage.removeItem(storageKey);
    $('transfer').reset();
  } catch (e) {
    if (e.status >= 400 && e.status < 500) sessionStorage.removeItem(storageKey);
    notice(e.status >= 400 && e.status < 500 ? e.message : 'Transfer status unknown. Check activity or retry the same details.', true);
  } finally {
    $('confirmBox').close();
    sending = $('send').disabled = $('cancel').disabled = false;
  }
  if (result) {
    notice((result.replayed ? 'Already processed' : 'Transfer complete') + ' · Receipt #' + result.receipt.id);
    try { await load(); } catch { notice('Transfer recorded. Refresh to see the updated balance.'); }
  }
};
for (const id of ['refresh', 'more']) {
  $(id).onclick = async () => {
    $('more').disabled = $('refresh').disabled = true;
    notice();
    try { await load(id === 'more'); } catch (e) { notice(e.message, true); }
    finally { $('more').disabled = $('refresh').disabled = false; }
  };
}
load().catch(e => { guest(); if (e.status !== 401) notice(e.message, true); });
