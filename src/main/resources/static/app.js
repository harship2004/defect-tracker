// Software Defect Tracker & Analyzer - browser UI. Talks to the JSON API under /api.

const STATUSES = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'REOPENED'];
const SEVERITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH'];
const FIELD_KEYS = ['projectId', 'title', 'description', 'severity', 'priority', 'status', 'assignee', 'reportedBy'];

const state = { projects: [], projectId: '', defects: [] };
const $ = (id) => document.getElementById(id);

// ---------- helpers ----------

function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, (c) => (
        { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]
    ));
}

// "IN_PROGRESS" -> "In progress"
function label(text) {
    if (!text) return '';
    const s = text.replace(/_/g, ' ').toLowerCase();
    return s.charAt(0).toUpperCase() + s.slice(1);
}

function query(params) {
    const q = new URLSearchParams();
    for (const [key, value] of Object.entries(params)) {
        if (value) q.append(key, value);
    }
    const s = q.toString();
    return s ? '?' + s : '';
}

function showMessage(text, isError = false) {
    const el = $('message');
    el.textContent = text;
    el.className = 'message' + (isError ? ' error' : '');
    clearTimeout(showMessage.timer);
    showMessage.timer = setTimeout(() => el.classList.add('hidden'), 4000);
}

async function api(method, path, data) {
    const options = { method, headers: {} };
    if (data) {
        const body = new URLSearchParams();
        for (const [key, value] of Object.entries(data)) {
            if (value !== null && value !== undefined && value !== '') body.append(key, value);
        }
        options.body = body;
    }
    const res = await fetch('/api' + path, options);
    const json = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(json.error || `Request failed (${res.status})`);
    return json;
}

function populateSelect(select, values, { includeAll = false, labels = label } = {}) {
    const options = values.map((v) => `<option value="${esc(v)}">${esc(labels(v))}</option>`).join('');
    select.innerHTML = (includeAll ? '<option value="">All</option>' : '') + options;
}

// ---------- projects ----------

async function loadProjects() {
    state.projects = await api('GET', '/projects');

    const picker = $('projectSelect');
    picker.innerHTML = '<option value="">All projects</option>' +
        state.projects.map((p) => `<option value="${p.id}">${esc(p.name)}</option>`).join('');
    picker.value = state.projectId;
    state.projectId = picker.value;

    $('f-projectId').innerHTML = state.projects.map((p) => `<option value="${p.id}">${esc(p.name)}</option>`).join('');
}

$('projectForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const created = await api('POST', '/projects', { name: $('newProjectName').value.trim() });
        $('newProjectName').value = '';
        state.projectId = String(created.id);
        await loadProjects();
        await refreshAll();
        showMessage(`Project "${created.name}" created`);
    } catch (err) {
        showMessage(err.message, true);
    }
});

$('projectSelect').addEventListener('change', () => {
    state.projectId = $('projectSelect').value;
    refreshAll();
});

// ---------- analyzer ----------

function renderBars(id, counts, format = label) {
    const entries = Object.entries(counts);
    const max = Math.max(1, ...entries.map(([, v]) => v));
    $(id).innerHTML = entries.length
        ? entries.map(([key, value]) => `
            <div class="bar-row">
                <span class="bar-label">${esc(format(key))}</span>
                <div class="bar-track"><div class="bar-fill" style="width:${(value / max) * 100}%"></div></div>
                <span class="bar-value">${value}</span>
            </div>`).join('')
        : '<p class="muted">No data yet.</p>';
}

async function loadDashboard() {
    const a = await api('GET', '/analytics' + query({ projectId: state.projectId }));
    const s = a.summary;

    $('statTotal').textContent = s.total;
    $('statOpen').textContent = s.open;
    $('statClosed').textContent = s.closed;
    $('statAvg').textContent = s.avgDaysToResolve === null ? 'n/a' : s.avgDaysToResolve.toFixed(1);
    $('statStale').textContent = s.highOrCriticalOpenOver7Days;

    renderBars('barsStatus', a.byStatus);
    renderBars('barsSeverity', a.bySeverity);
    renderBars('barsPriority', a.byPriority);

    $('trendBody').innerHTML = a.monthlyTrend.map((row) =>
        `<tr><td>${esc(row.month)}</td><td>${row.created}</td><td>${row.resolved}</td></tr>`).join('');

    const byAssignee = Object.fromEntries(a.openByAssignee.map((r) => [r.assignee, r.count]));
    renderBars('barsAssignee', byAssignee, (name) => name);
}

// ---------- defects ----------

async function loadDefects() {
    state.defects = await api('GET', '/defects' + query({
        projectId: state.projectId,
        status: $('filterStatus').value,
        severity: $('filterSeverity').value,
        q: $('filterText').value.trim(),
    }));
    renderDefects();
}

function renderDefects() {
    const tbody = $('defectRows');
    if (!state.defects.length) {
        tbody.innerHTML = '<tr><td colspan="9" class="muted">No defects match these filters.</td></tr>';
        return;
    }
    tbody.innerHTML = state.defects.map((d) => `
        <tr>
            <td>#${d.id}</td>
            <td><strong>${esc(d.title)}</strong><div class="muted small">${esc(d.projectName)}</div></td>
            <td><span class="pill sev-${esc(d.severity)}">${label(d.severity)}</span></td>
            <td>${label(d.priority)}</td>
            <td>
                <select class="status-select" data-status="${d.id}" aria-label="Status of defect ${d.id}">
                    ${STATUSES.map((s) => `<option value="${s}" ${s === d.status ? 'selected' : ''}>${label(s)}</option>`).join('')}
                </select>
            </td>
            <td>${d.assignee ? esc(d.assignee) : '<span class="muted">Unassigned</span>'}</td>
            <td>${esc(d.reportedBy)}</td>
            <td class="small">${esc(d.createdAt)}</td>
            <td class="actions">
                <button type="button" data-edit="${d.id}">Edit</button>
                <button type="button" class="danger" data-delete="${d.id}">Delete</button>
            </td>
        </tr>`).join('');
}

function formValuesFrom(defect) {
    const values = {};
    for (const key of FIELD_KEYS) values[key] = defect[key];
    return values;
}

// Quick status change from the table
$('defectRows').addEventListener('change', async (e) => {
    const select = e.target.closest('select[data-status]');
    if (!select) return;
    const defect = state.defects.find((d) => String(d.id) === select.dataset.status);
    try {
        await api('PUT', `/defects/${defect.id}`, { ...formValuesFrom(defect), status: select.value });
        showMessage(`Defect #${defect.id} is now ${label(select.value)}`);
        refreshAll();
    } catch (err) {
        showMessage(err.message, true);
        loadDefects();
    }
});

// Edit and delete buttons
$('defectRows').addEventListener('click', async (e) => {
    const editBtn = e.target.closest('[data-edit]');
    const deleteBtn = e.target.closest('[data-delete]');
    if (editBtn) {
        openDefectDialog(state.defects.find((d) => String(d.id) === editBtn.dataset.edit));
    } else if (deleteBtn) {
        if (!confirm('Delete this defect? This cannot be undone.')) return;
        try {
            await api('DELETE', `/defects/${deleteBtn.dataset.delete}`);
            showMessage('Defect deleted');
            refreshAll();
        } catch (err) {
            showMessage(err.message, true);
        }
    }
});

function openDefectDialog(defect = null) {
    const base = defect || {
        projectId: state.projectId || state.projects[0]?.id || '',
        severity: 'MEDIUM',
        priority: 'MEDIUM',
        status: 'OPEN',
    };
    $('dialogTitle').textContent = defect ? `Edit defect #${defect.id}` : 'New defect';
    $('f-id').value = defect ? defect.id : '';
    for (const key of FIELD_KEYS) {
        const el = $('f-' + key);
        el.value = base[key] ?? '';
    }
    $('defectDialog').showModal();
}

$('newDefectBtn').addEventListener('click', () => {
    if (!state.projects.length) {
        showMessage('Create a project first.', true);
        return;
    }
    openDefectDialog(null);
});

$('cancelDefect').addEventListener('click', () => $('defectDialog').close());

$('defectForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const id = $('f-id').value;
    const payload = {};
    for (const key of FIELD_KEYS) payload[key] = $('f-' + key).value.trim();
    try {
        if (id) {
            await api('PUT', `/defects/${id}`, payload);
        } else {
            await api('POST', '/defects', payload);
        }
        $('defectDialog').close();
        showMessage(id ? 'Defect updated' : 'Defect created');
        refreshAll();
    } catch (err) {
        showMessage(err.message, true);
    }
});

$('filterStatus').addEventListener('change', loadDefects);
$('filterSeverity').addEventListener('change', loadDefects);
let searchTimer;
$('filterText').addEventListener('input', () => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(loadDefects, 300);
});

// ---------- tabs and startup ----------

document.querySelectorAll('.tab').forEach((btn) => {
    btn.addEventListener('click', () => {
        document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('active', b === btn));
        document.querySelectorAll('.panel').forEach((p) => p.classList.toggle('active', p.id === btn.dataset.tab));
    });
});

async function refreshAll() {
    try {
        await Promise.all([loadDashboard(), loadDefects()]);
    } catch (err) {
        showMessage(err.message, true);
    }
}

async function init() {
    populateSelect($('filterStatus'), STATUSES, { includeAll: true });
    populateSelect($('filterSeverity'), SEVERITIES, { includeAll: true });
    populateSelect($('f-severity'), SEVERITIES);
    populateSelect($('f-priority'), PRIORITIES);
    populateSelect($('f-status'), STATUSES);

    try {
        await loadProjects();
        await refreshAll();
    } catch (err) {
        showMessage(err.message, true);
    }
}

init();
