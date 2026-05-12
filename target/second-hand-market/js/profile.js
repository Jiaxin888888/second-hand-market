const PROFILE_API = 'api/user/profile';
const MY_PRODUCTS_API = 'api/user/products';
const MESSAGES_API = 'api/messages';
const DEFAULT_AVATAR = 'https://images.unsplash.com/photo-1517841905240-472988babdf9?auto=format&fit=crop&w=300&q=80';
let myProducts = [];
let myMessages = [];

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('profileForm').addEventListener('submit', saveProfile);
    document.getElementById('editProductForm').addEventListener('submit', saveProductEdit);
    document.getElementById('replyMessageForm').addEventListener('submit', sendReplyMessage);
    document.getElementById('refreshMessagesBtn').addEventListener('click', loadMessages);
    document.getElementById('products-tab').addEventListener('shown.bs.tab', loadMyProducts);
    document.getElementById('messages-tab').addEventListener('shown.bs.tab', loadMessages);
    loadProfile();
    loadMyProducts();
    loadMessages();
});

async function loadProfile() {
    const alertBox = document.getElementById('profileAlert');
    hideProfileAlert(alertBox);
    try {
        const response = await fetch(PROFILE_API);
        const data = await response.json();
        if (response.status === 401) {
            window.location.href = 'login.html?redirect=profile';
            return;
        }
        if (!response.ok) {
            throw new Error(data.error || '加载资料失败');
        }
        fillProfile(data.user);
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

async function loadMessages() {
    const alertBox = document.getElementById('profileAlert');
    try {
        const response = await fetch(MESSAGES_API);
        const data = await response.json();
        if (response.status === 401) {
            return;
        }
        if (!response.ok) {
            throw new Error(data.error || '加载消息失败');
        }
        myMessages = data.messages || [];
        renderMessages(myMessages);
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

function renderMessages(messages) {
    const list = document.getElementById('messageList');
    const empty = document.getElementById('messageEmpty');
    list.innerHTML = messages.map(message => `
        <article class="message-item ${message.incoming && !message.isRead ? 'unread' : ''}">
            <img src="${escapeHtml(message.productImage || DEFAULT_AVATAR)}" alt="${escapeHtml(message.productTitle || '消息')}" class="message-thumb">
            <div class="message-body">
                <div class="d-flex justify-content-between gap-3 flex-wrap">
                    <strong>${message.incoming ? '来自' : '发给'} ${escapeHtml(message.incoming ? message.senderName : message.receiverName)}</strong>
                    <span class="small text-secondary">${escapeHtml(message.createdAt)}</span>
                </div>
                <div class="small text-secondary mb-2">关联商品：${escapeHtml(message.productTitle || '无')}</div>
                <p class="mb-3">${escapeHtml(message.content)}</p>
                <div class="d-flex gap-2">
                    <button class="btn btn-sm btn-outline-success" type="button" onclick="openReplyMessage(${message.id})">回复</button>
                    ${message.incoming && !message.isRead ? `<button class="btn btn-sm btn-outline-secondary" type="button" onclick="markMessageRead(${message.id})">标记已读</button>` : ''}
                </div>
            </div>
        </article>
    `).join('');
    empty.classList.toggle('d-none', messages.length > 0);
}

function openReplyMessage(id) {
    const message = myMessages.find(item => item.id === id);
    if (!message) {
        return;
    }
    const receiverId = message.incoming ? message.senderId : message.receiverId;
    document.getElementById('replyReceiverId').value = receiverId;
    document.getElementById('replyProductId').value = message.productId || '';
    document.getElementById('replyTargetText').textContent = `回复 ${message.incoming ? message.senderName : message.receiverName} · ${message.productTitle || '无关联商品'}`;
    document.getElementById('replyContent').value = '';
    new bootstrap.Modal(document.getElementById('replyMessageModal')).show();
}

async function sendReplyMessage(event) {
    event.preventDefault();
    const alertBox = document.getElementById('profileAlert');
    const body = new URLSearchParams();
    body.set('receiverId', document.getElementById('replyReceiverId').value);
    body.set('productId', document.getElementById('replyProductId').value);
    body.set('content', document.getElementById('replyContent').value);
    try {
        const response = await fetch(MESSAGES_API, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '回复失败');
        }
        bootstrap.Modal.getInstance(document.getElementById('replyMessageModal')).hide();
        showProfileAlert(alertBox, '回复已发送', 'success');
        loadMessages();
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

async function markMessageRead(id) {
    const body = new URLSearchParams();
    body.set('action', 'read');
    body.set('messageId', id);
    await fetch(MESSAGES_API, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
        body
    });
    loadMessages();
}

async function loadMyProducts() {
    const alertBox = document.getElementById('profileAlert');
    try {
        const response = await fetch(MY_PRODUCTS_API);
        const data = await response.json();
        if (response.status === 401) {
            return;
        }
        if (!response.ok) {
            throw new Error(data.error || '加载我的商品失败');
        }
        myProducts = data.products || [];
        renderMyProducts(myProducts);
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

function renderMyProducts(products) {
    const rows = document.getElementById('myProductRows');
    const empty = document.getElementById('myProductEmpty');
    rows.innerHTML = products.map(product => `
        <tr>
            <td>
                <div class="d-flex align-items-center gap-3">
                    <img class="admin-thumb" src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.title)}">
                    <div>
                        <a class="fw-bold text-decoration-none text-dark" href="detail.html?id=${product.id}" target="_blank">${escapeHtml(product.title)}</a>
                        <div class="small text-secondary">${escapeHtml(product.category)} · ${escapeHtml(product.location)}</div>
                    </div>
                </div>
            </td>
            <td class="fw-bold text-danger">¥${formatPrice(product.price)}</td>
            <td>${statusBadge(product.status)}</td>
            <td class="text-secondary small">${escapeHtml(product.createdAt)}</td>
            <td class="text-end">
                <div class="btn-group btn-group-sm">
                    <button class="btn btn-outline-success" type="button" onclick="openEditProduct(${product.id})">编辑</button>
                    ${product.status !== 'DELETED' ? `<button class="btn btn-outline-danger" type="button" onclick="operateMyProduct(${product.id}, 'delete')">下架</button>` : ''}
                    ${product.status === 'DELETED' ? `<button class="btn btn-outline-secondary" type="button" onclick="operateMyProduct(${product.id}, 'restore')">恢复</button>` : ''}
                    ${product.status !== 'SOLD' && product.status !== 'DELETED' ? `<button class="btn btn-outline-secondary" type="button" onclick="operateMyProduct(${product.id}, 'sold')">已售</button>` : ''}
                </div>
            </td>
        </tr>
    `).join('');
    empty.classList.toggle('d-none', products.length > 0);
}

function openEditProduct(id) {
    const product = myProducts.find(item => item.id === id);
    if (!product) {
        return;
    }
    document.getElementById('editProductId').value = product.id;
    document.getElementById('editImageUrl').value = product.imageUrl || '';
    document.getElementById('editTitle').value = product.title || '';
    document.getElementById('editPrice').value = product.price || '';
    document.getElementById('editCategory').value = product.category || '数码电子';
    document.getElementById('editCondition').value = product.conditionLevel || '八成新';
    document.getElementById('editContact').value = product.contact || '';
    document.getElementById('editLocation').value = product.location || '';
    document.getElementById('editDescription').value = product.description || '';
    new bootstrap.Modal(document.getElementById('editProductModal')).show();
}

async function saveProductEdit(event) {
    event.preventDefault();
    const id = document.getElementById('editProductId').value;
    const body = new URLSearchParams(new FormData(event.target));
    body.set('action', 'update');
    const alertBox = document.getElementById('profileAlert');
    try {
        const response = await fetch(`${MY_PRODUCTS_API}/${id}`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '保存商品失败');
        }
        bootstrap.Modal.getInstance(document.getElementById('editProductModal')).hide();
        showProfileAlert(alertBox, '商品已更新', 'success');
        loadMyProducts();
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

async function operateMyProduct(id, action) {
    const body = new URLSearchParams();
    body.set('action', action);
    if (action === 'delete') {
        body.set('reason', '用户自行下架');
    }
    const alertBox = document.getElementById('profileAlert');
    try {
        const response = await fetch(`${MY_PRODUCTS_API}/${id}`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '操作失败');
        }
        showProfileAlert(alertBox, '操作成功', 'success');
        loadMyProducts();
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

async function saveProfile(event) {
    event.preventDefault();
    const alertBox = document.getElementById('profileAlert');
    hideProfileAlert(alertBox);
    try {
        const response = await fetch(PROFILE_API, {
            method: 'POST',
            body: new FormData(event.target)
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '保存失败');
        }
        showProfileAlert(alertBox, data.message || '资料已保存', 'success');
        await loadProfile();
        if (typeof renderUserNav === 'function') {
            renderUserNav();
        }
    } catch (error) {
        showProfileAlert(alertBox, error.message, 'danger');
    }
}

function fillProfile(user) {
    document.getElementById('username').value = user.username || '';
    document.getElementById('nickname').value = user.nickname || '';
    document.getElementById('phone').value = user.phone || '';
    document.getElementById('email').value = user.email || '';
    document.getElementById('avatarUrl').value = user.avatarUrl || '';
    document.getElementById('bio').value = user.bio || '';
    document.getElementById('profileTitle').textContent = user.nickname || user.username || '我的账户';
    document.getElementById('profileMeta').textContent = `用户名：${user.username || '-'} · 创建时间：${formatDateText(user.createdAt)}`;
    document.getElementById('profileAvatar').src = user.avatarUrl || DEFAULT_AVATAR;
}

function formatDateText(value) {
    if (!value) {
        return '-';
    }
    return value.replace('.0', '');
}

function showProfileAlert(element, message, type) {
    element.className = `alert alert-${type} mt-4`;
    element.textContent = message;
}

function hideProfileAlert(element) {
    element.className = 'alert d-none mt-4';
    element.textContent = '';
}

function statusBadge(status) {
    const map = {
        ON_SALE: ['在售', 'success'],
        SOLD: ['已售', 'secondary'],
        DELETED: ['已下架', 'danger'],
        PENDING: ['待审核', 'warning']
    };
    const item = map[status] || [status, 'secondary'];
    return `<span class="badge text-bg-${item[1]}">${item[0]}</span>`;
}

function formatPrice(price) {
    return Number(price || 0).toLocaleString('zh-CN', { maximumFractionDigits: 2 });
}

function escapeHtml(value) {
    return String(value ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#039;');
}
