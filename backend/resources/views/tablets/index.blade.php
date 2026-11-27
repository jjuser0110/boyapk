@extends('layouts.app')

@section('content')
<style>
    .toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
    .stats { display: flex; gap: 18px; color: var(--muted); }
    .stats b { color: var(--text); font-size: 20px; margin-right: 4px; }
    table { width: 100%; border-collapse: collapse; }
    th, td { text-align: left; padding: 12px 14px; border-bottom: 1px solid var(--line); vertical-align: middle; }
    th { font-size: 12px; text-transform: uppercase; letter-spacing: .04em; color: var(--muted); font-weight: 600; }
    tr:last-child td { border-bottom: 0; }
    .dot { display: inline-block; width: 9px; height: 9px; border-radius: 50%; margin-right: 6px; }
    .badge { display: inline-block; padding: 3px 9px; border-radius: 99px; font-size: 12px; font-weight: 600; }
    .badge-youtube { background: #fee2e2; color: #991b1b; }
    .badge-site { background: #dcfce7; color: #166534; }
    .badge-login { background: #fef3c7; color: #92400e; }
    .muted { color: var(--muted); font-size: 13px; }
    .name { font-weight: 600; cursor: pointer; }
    .name:hover { text-decoration: underline dotted; }
    .actions { display: flex; gap: 6px; justify-content: flex-end; }
    .empty { padding: 40px; text-align: center; color: var(--muted); }
</style>

<div class="toolbar">
    <div class="stats">
        <span><b id="stat-total">0</b>tablets</span>
        <span><b id="stat-online">0</b>online</span>
        <span><b id="stat-site">0</b>on FsMart</span>
    </div>
    <div style="display:flex;gap:8px;">
        <button class="btn-primary" onclick="sendAll('connect')">Connect all</button>
        <button class="btn-danger" onclick="sendAll('close')">Close all</button>
    </div>
</div>

<div class="card">
    <table>
        <thead>
        <tr>
            <th>Tablet</th>
            <th>Status</th>
            <th>Showing</th>
            <th>FsMart login</th>
            <th>Last seen</th>
            <th style="text-align:right;">Actions</th>
        </tr>
        </thead>
        <tbody id="rows">
        <tr><td colspan="6" class="empty">Loading…</td></tr>
        </tbody>
    </table>
</div>

<p class="muted" style="margin-top:14px;">
    Tablets appear here by themselves the first time the app starts with this server's address.
    Click a tablet's name to rename it. The list refreshes every 3 seconds.
</p>
@endsection

@push('scripts')
<script>
    const csrf = document.querySelector('meta[name=csrf-token]').content;
    const base = @json(url('/tablets'));
    let byId = {};
    const screenLabel = { youtube: 'YouTube', site: 'FsMart', login: 'Login page' };

    async function api(method, path, body) {
        const res = await fetch(base + path, {
            method,
            headers: { 'X-CSRF-TOKEN': csrf, 'Accept': 'application/json', 'Content-Type': 'application/json' },
            body: body ? JSON.stringify(body) : undefined,
        });
        if (res.status === 401 || res.status === 419) { location.reload(); return null; }
        if (!res.ok) throw new Error('Request failed (' + res.status + ')');
        return res.json();
    }

    function esc(s) {
        return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    }

    function render(tablets) {
        byId = Object.fromEntries(tablets.map(t => [t.id, t]));
        document.getElementById('stat-total').textContent = tablets.length;
        document.getElementById('stat-online').textContent = tablets.filter(t => t.online).length;
        document.getElementById('stat-site').textContent = tablets.filter(t => t.online && t.screen === 'site').length;

        const rows = document.getElementById('rows');
        if (!tablets.length) {
            rows.innerHTML = '<tr><td colspan="6" class="empty">No tablets yet. Install the app on a tablet and set this server in it.</td></tr>';
            return;
        }
        rows.innerHTML = tablets.map(t => `
            <tr>
                <td>
                    <div class="name" title="Click to rename" onclick="rename(${t.id})">${esc(t.name)}</div>
                    <div class="muted">${esc(t.model || '')}${t.app_version ? ' · v' + esc(t.app_version) : ''}${t.ip ? ' · ' + esc(t.ip) : ''}</div>
                </td>
                <td>
                    <span class="dot" style="background:${t.online ? 'var(--ok)' : '#9ca3af'}"></span>${t.online ? 'Online' : 'Offline'}
                </td>
                <td><span class="badge badge-${esc(t.screen)}">${esc(screenLabel[t.screen] || t.screen)}</span></td>
                <td>
                    ${t.has_login
                        ? `<span class="muted" title="Signs in as ${esc(t.site_username)}">🔑 ${esc(t.site_username)}</span>`
                        : '<span class="muted">—</span>'}
                </td>
                <td class="muted">${esc(t.last_seen || 'never')}</td>
                <td>
                    <div class="actions">
                        <button class="btn-primary" onclick="send(${t.id}, 'connect', this)" ${t.online ? '' : 'disabled'}>Connect</button>
                        <button class="btn-danger" onclick="send(${t.id}, 'close', this)" ${t.online ? '' : 'disabled'}>Close</button>
                        <button class="btn-light" onclick="setLogin(${t.id})" title="Set the FsMart login used on Connect">Login</button>
                        <button class="btn-light" onclick="removeTablet(${t.id})" title="Remove from list">✕</button>
                    </div>
                </td>
            </tr>`).join('');
    }

    async function refresh() {
        try {
            const data = await api('GET', '/data');
            if (data) render(data);
        } catch (e) { /* keep last view, try again next tick */ }
    }

    async function send(id, command, btn) {
        btn.disabled = true;
        try { await api('POST', '/' + id + '/' + command); } catch (e) { alert(e.message); }
        setTimeout(refresh, 1500);
    }

    async function sendAll(command) {
        const label = command === 'connect' ? 'Connect ALL tablets to FsMart?' : 'Close FsMart on ALL tablets?';
        if (!confirm(label)) return;
        try { await api('POST', command === 'connect' ? '/connect-all' : '/close-all'); } catch (e) { alert(e.message); }
        setTimeout(refresh, 1500);
    }

    async function rename(id) {
        const current = byId[id]?.name || '';
        const name = prompt('Tablet name', current);
        if (!name || name === current) return;
        try { await api('PATCH', '/' + id, { name }); } catch (e) { alert(e.message); }
        refresh();
    }

    async function setLogin(id) {
        const t = byId[id] || {};
        const username = prompt('FsMart username for ' + (t.name || 'this tablet') + '\n(leave empty to clear):', t.site_username || '');
        if (username === null) return;
        let password = '';
        if (username !== '') {
            password = prompt('FsMart password for ' + username + ':', '');
            if (password === null) return;
        }
        try { await api('POST', '/' + id + '/login', { site_username: username, site_password: password }); }
        catch (e) { alert(e.message); }
        refresh();
    }

    async function removeTablet(id) {
        const name = byId[id]?.name || '';
        if (!confirm('Remove "' + name + '" from the list? It will add itself again if the app is still running.')) return;
        try { await api('DELETE', '/' + id); } catch (e) { alert(e.message); }
        refresh();
    }

    refresh();
    setInterval(refresh, 3000);
</script>
@endpush
