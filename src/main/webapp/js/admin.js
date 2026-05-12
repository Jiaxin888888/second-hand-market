const ADMIN_AUTH_API = 'api/admin/auth';
const ADMIN_PRODUCTS_API = 'api/admin/products';
let adminDebounceTimer;

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('adminLoginForm').addEventListener('submit', login);
    document.getElementById('logoutBtn').addEventListener('click', logout);
    document.getElementById('adminSearchBtn').addEventListener('click', loadAdminProducts);
    document.getElementById('adminKeyword').addEventListener('input', () => {
        window.clearTimeout(adminDebounceTimer);
        adminDebounceTimer = window.setTimeout(loadAdminProducts, 250);
    });
    document.getElementById('adminStatus').addEventListener('change', loadAdminProducts);
    checkSession();
});

async function checkSession() {
    const response = await fetch(ADMIN_AUTH_API);
    const data = await response.json();
    if (data.loggedIn) {
        showAdminPanel(data.adminName);
        loadAdminProducts();
    }
}

async function login(event) {
    event.preventDefault();
    const alertBox = document.getElementById('loginAlert');
    alertBox.className = 'alert d-none';
    try {
        const response = await fetch(ADMIN_AUTH_API, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: new URLSearchParams(new FormData(event.target))
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '登录失败');
        }
        showAdminPanel(data.adminName);
        loadAdminProducts();
    } catch (error) {
        alertBox.className = 'alert alert-danger';
        alertBox.textContent = error.message;
    }
}

async function logout() {
    await fetch(ADMIN_AUTH_API, { method: 'DELETE' });
    document.getElementById('loginPanel').classList.remove('d-none');
    document.getElementById('adminPanel').classList.add('d-none');
    document.getElementById('logoutBtn').classList.add('d-none');
}

function showAdminPanel(name) {
    document.getElementById('loginPanel').classList.add('d-none');
    document.getElementById('adminPanel').classList.remove('d-none');
    document.getElementById('logoutBtn').classList.remove('d-none');
    document.getElementById('adminNameText').textContent = `当前管理员：${name || '管理员'}`;
}

async function loadAdminProducts() {
    const params = new URLSearchParams();
    const keyword = document.getElementById('adminKeyword').value.trim();
    const status = document.getElementById('adminStatus').value;
    if (keyword) {
        params.set('keyword', keyword);
    }
    params.set('status', status);

    const response = await fetch(`${ADMIN_PRODUCTS_API}?${params.toString()}`);
    const data = await response.json();
    if (!response.ok) {
        alert(data.error || '加载失败');
        return;
    }
    renderRows(data.products);
    renderStats(data.stats.statuses);
}

function renderRows(products) {
    const tbody = document.getElementById('adminProductRows');
    tbody.innerHTML = products.map(product => `
        <tr>
            <td>
                <div class="d-flex align-items-center gap-3">
                    <img class="admin-thumb" src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.title)}">
                    <div>
                        <a class="fw-bold text-decoration-none text-dark" href="detail.html?id=${product.id}" target="_blank">${escapeHtml(product.title)}</a>
                        <div class="small text-secondary">${escapeHtml(product.createdAt)}</div>
                    </div>
                </div>
            </td>
            <td>${escapeHtml(product.category)}</td>
            <td class="fw-bold text-danger">¥${formatPrice(product.price)}</td>
            <td>
                <div>${escapeHtml(product.seller)}</div>
                <div class="small text-secondary">${escapeHtml(product.contact)}</div>
            </td>
            <td>${statusBadge(product.status)}</td>
            <td class="small text-secondary">${deleteInfo(product)}</td>
            <td class="text-end">
                <div class="btn-group btn-group-sm">
                    ${product.status !== 'DELETED' ? `<button class="btn btn-outline-danger" onclick="deleteProduct(${product.id})">删除</button>` : ''}
                    ${product.status === 'DELETED' ? `<button class="btn btn-outline-success" onclick="operate(${product.id}, 'restore')">恢复</button>` : ''}
                    ${product.status !== 'SOLD' && product.status !== 'DELETED' ? `<button class="btn btn-outline-secondary" onclick="operate(${product.id}, 'sold')">已售</button>` : ''}
                </div>
            </td>
        </tr>
    `).join('');
}

function renderStats(stats) {
    const labels = { ON_SALE: '在售', SOLD: '已售', DELETED: '已删除', PENDING: '待审核' };
    document.getElementById('statusStats').innerHTML = stats.map(item => `
        <span class="status-pill">${labels[item.name] || item.name}<strong>${item.count}</strong></span>
    `).join('');
}

async function deleteProduct(id) {
    const reason = window.prompt('请输入删除原因', '违规或不适合展示');
    if (reason === null) {
        return;
    }
    await operate(id, 'delete', reason);
}

async function operate(id, action, reason = '') {
    const body = new URLSearchParams();
    body.set('action', action);
    if (reason) {
        body.set('reason', reason);
    }
    const response = await fetch(`${ADMIN_PRODUCTS_API}/${id}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
        body
    });
    const data = await response.json();
    if (!response.ok) {
        alert(data.error || '操作失败');
        return;
    }
    loadAdminProducts();
}

function deleteInfo(product) {
    if (product.status !== 'DELETED') {
        return '-';
    }
    return `${escapeHtml(product.deletedAt)} ${escapeHtml(product.deletedByName)}<br>${escapeHtml(product.deleteReason)}`;
}

function statusBadge(status) {
    const map = {
        ON_SALE: ['在售', 'success'],
        SOLD: ['已售', 'secondary'],
        DELETED: ['已删除', 'danger'],
        PENDING: ['待审核', 'warning']
    };
    const item = map[status] || [status, 'secondary'];
    return `<span class="badge text-bg-${item[1]}">${item[0]}</span>`;
}

function formatPrice(price) {
    return Number(price).toLocaleString('zh-CN', { maximumFractionDigits: 2 });
}

function escapeHtml(value) {
    return String(value ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#039;');
}
