const API_BASE = 'api/products';
const chartColors = ['#16875b', '#2b6cb0', '#d97706', '#7c3aed', '#dc2626', '#0891b2', '#4d7c0f'];
const categories = ['全部', '数码电子', '家具家居', '图书教材', '运动户外', '家用电器', '服饰鞋包', '游戏娱乐'];

let categoryChart;
let priceChart;
let activeCategory = '全部';
let debounceTimer;

document.addEventListener('DOMContentLoaded', () => {
    if (document.getElementById('productList')) {
        initIndexPage();
    }
    if (document.getElementById('publishForm')) {
        initPublishPage();
    }
    if (document.getElementById('detailShell')) {
        initDetailPage();
    }
});

function initIndexPage() {
    const keywordInput = document.getElementById('keywordInput');
    const categorySelect = document.getElementById('categorySelect');
    const minPriceRange = document.getElementById('minPriceRange');
    const maxPriceRange = document.getElementById('maxPriceRange');
    const resetBtn = document.getElementById('resetBtn');

    renderCategoryButtons();
    keywordInput.addEventListener('input', () => debounce(loadProducts, 250));
    categorySelect.addEventListener('change', () => {
        activeCategory = categorySelect.value;
        updateCategoryHighlight();
        loadProducts();
    });
    minPriceRange.addEventListener('input', () => {
        normalizePriceRange('min');
        debounce(loadProducts, 120);
    });
    maxPriceRange.addEventListener('input', () => {
        normalizePriceRange('max');
        debounce(loadProducts, 120);
    });
    resetBtn.addEventListener('click', () => {
        keywordInput.value = '';
        categorySelect.value = '全部';
        minPriceRange.value = '0';
        maxPriceRange.value = '3000';
        activeCategory = '全部';
        updatePriceText();
        updateCategoryHighlight();
        loadProducts();
    });

    updatePriceText();
    loadProducts();
}

async function loadProducts() {
    const keyword = document.getElementById('keywordInput').value.trim();
    const minPrice = document.getElementById('minPriceRange').value;
    const maxPrice = document.getElementById('maxPriceRange').value;
    const categorySelect = document.getElementById('categorySelect');
    const category = categorySelect.value;
    const params = new URLSearchParams();

    if (keyword) {
        params.set('keyword', keyword);
    }
    if (category && category !== '全部') {
        params.set('category', category);
    }
    if (Number(minPrice) > 0) {
        params.set('minPrice', minPrice);
    }
    if (Number(maxPrice) < 3000) {
        params.set('maxPrice', maxPrice);
    }

    try {
        const response = await fetch(`${API_BASE}?${params.toString()}`);
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '商品加载失败');
        }
        renderProducts(data.products);
        renderCharts(data.stats);
        document.getElementById('totalCount').textContent = data.products.length;
        document.getElementById('resultText').textContent = `共找到 ${data.products.length} 件商品`;
        document.getElementById('activeCategoryText').textContent = category === '全部' ? '全部分类' : category;
        updateCategoryHighlight();
    } catch (error) {
        document.getElementById('resultText').textContent = error.message;
    }
}

function renderCategoryButtons() {
    const box = document.getElementById('categoryButtons');
    box.innerHTML = categories.map(category => `
        <button class="category-filter-btn${category === activeCategory ? ' active' : ''}" type="button" data-category="${category}">
            ${category}
        </button>
    `).join('');

    box.addEventListener('click', (event) => {
        const button = event.target.closest('[data-category]');
        if (!button) {
            return;
        }
        activeCategory = button.dataset.category;
        document.getElementById('categorySelect').value = activeCategory;
        updateCategoryHighlight();
        loadProducts();
    });
}

function updateCategoryHighlight() {
    document.querySelectorAll('.category-filter-btn').forEach(button => {
        button.classList.toggle('active', button.dataset.category === activeCategory);
    });
}

function renderProducts(products) {
    const productList = document.getElementById('productList');
    const emptyState = document.getElementById('emptyState');

    productList.innerHTML = products.map(product => `
        <div class="col-md-6 col-xl-4">
            <article class="product-card">
                <img class="product-image" src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.title)}">
                <div class="p-3">
                    <div class="d-flex align-items-center justify-content-between gap-2 mb-2">
                        <span class="category-badge">${escapeHtml(product.category)}</span>
                        <span class="condition-badge">${escapeHtml(product.conditionLevel)}</span>
                    </div>
                    <a class="product-title mb-2" href="detail.html?id=${product.id}">${escapeHtml(product.title)}</a>
                    <div class="product-price mb-2">¥${formatPrice(product.price)}</div>
                    <p class="text-secondary small mb-3">${escapeHtml(product.location)} · ${escapeHtml(product.seller)}</p>
                    <a class="btn btn-outline-success w-100" href="detail.html?id=${product.id}">查看详情</a>
                </div>
            </article>
        </div>
    `).join('');

    emptyState.classList.toggle('d-none', products.length > 0);
}

function renderCharts(stats) {
    const categoryLabels = stats.categories.map(item => item.name);
    const categoryValues = stats.categories.map(item => item.count);
    const priceLabels = stats.priceBuckets.map(item => item.label);
    const priceValues = stats.priceBuckets.map(item => item.count);

    if (!categoryChart) {
        categoryChart = new Chart(document.getElementById('categoryChart'), {
            type: 'pie',
            data: {
                labels: categoryLabels,
                datasets: [{ data: categoryValues, backgroundColor: chartColors }]
            },
            options: {
                responsive: true,
                plugins: { legend: { position: 'bottom' } },
                onClick: (event, elements) => {
                    if (!elements.length) {
                        return;
                    }
                    const label = categoryChart.data.labels[elements[0].index];
                    activeCategory = label;
                    document.getElementById('categorySelect').value = label;
                    updateCategoryHighlight();
                    loadProducts();
                }
            }
        });
    } else {
        categoryChart.data.labels = categoryLabels;
        categoryChart.data.datasets[0].data = categoryValues;
        categoryChart.update();
    }

    if (!priceChart) {
        priceChart = new Chart(document.getElementById('priceChart'), {
            type: 'bar',
            data: {
                labels: priceLabels,
                datasets: [{
                    label: '商品数量',
                    data: priceValues,
                    backgroundColor: '#16875b',
                    borderRadius: 4
                }]
            },
            options: {
                responsive: true,
                scales: {
                    y: { beginAtZero: true, ticks: { precision: 0 } }
                },
                plugins: { legend: { display: false } }
            }
        });
    } else {
        priceChart.data.labels = priceLabels;
        priceChart.data.datasets[0].data = priceValues;
        priceChart.update();
    }
}

function initPublishPage() {
    const form = document.getElementById('publishForm');
    const alertBox = document.getElementById('formAlert');
    guardPublishPage(form);

    form.addEventListener('submit', async (event) => {
        event.preventDefault();
        alertBox.className = 'alert d-none';

        try {
            const response = await fetch(API_BASE, {
                method: 'POST',
                body: new FormData(form)
            });
            const data = await response.json();
            if (!response.ok) {
                throw new Error(data.error || '发布失败');
            }
            alertBox.className = 'alert alert-success';
            alertBox.textContent = '发布成功，正在跳转到商品详情...';
            setTimeout(() => {
                window.location.href = `detail.html?id=${data.id}`;
            }, 650);
        } catch (error) {
            if (error.message.includes('请先登录')) {
                setTimeout(() => {
                    window.location.href = 'login.html?redirect=publish';
                }, 800);
            }
            alertBox.className = 'alert alert-danger';
            alertBox.textContent = error.message;
        }
    });
}

async function guardPublishPage(form) {
    try {
        const response = await fetch('api/user/profile');
        const data = await response.json();
        if (response.status === 401) {
            form.classList.add('d-none');
            document.getElementById('loginRequiredAlert').classList.remove('d-none');
            return;
        }
        if (data.user && data.user.phone) {
            const contact = document.getElementById('contact');
            if (contact && !contact.value) {
                contact.value = data.user.phone;
            }
        }
    } catch (error) {
        form.classList.add('d-none');
        document.getElementById('loginRequiredAlert').classList.remove('d-none');
    }
}

async function initDetailPage() {
    const detailShell = document.getElementById('detailShell');
    const id = new URLSearchParams(window.location.search).get('id');
    if (!id) {
        detailShell.innerHTML = '<div class="detail-content"><h1 class="h4">缺少商品编号</h1></div>';
        return;
    }

    try {
        const response = await fetch(`${API_BASE}/${id}`);
        const product = await response.json();
        if (!response.ok) {
            throw new Error(product.error || '商品不存在');
        }
        detailShell.innerHTML = `
            <div class="row g-0">
                <div class="col-lg-6">
                    <img class="detail-image" src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.title)}">
                </div>
                <div class="col-lg-6 detail-content">
                    <div class="d-flex gap-2 mb-3">
                        <span class="category-badge">${escapeHtml(product.category)}</span>
                        <span class="condition-badge">${escapeHtml(product.conditionLevel)}</span>
                    </div>
                    <h1 class="h3 fw-bold mb-3">${escapeHtml(product.title)}</h1>
                    <div class="product-price mb-4">¥${formatPrice(product.price)}</div>
                    <div class="meta-grid mb-4">
                        <div class="meta-item"><small>发布人</small><strong>${escapeHtml(product.seller)}</strong></div>
                        <div class="meta-item"><small>联系方式</small><strong>${escapeHtml(product.contact)}</strong></div>
                        <div class="meta-item"><small>交易地点</small><strong>${escapeHtml(product.location)}</strong></div>
                        <div class="meta-item"><small>发布时间</small><strong>${escapeHtml(product.createdAt)}</strong></div>
                    </div>
                    <h2 class="h5 fw-bold">商品描述</h2>
                    <p class="text-secondary lh-lg">${escapeHtml(product.description)}</p>
                    <div class="d-flex gap-2 mt-4">
                        <button class="btn btn-success px-4" type="button" onclick='showContactSeller(${JSON.stringify(product).replace(/'/g, '&#039;')})'>联系卖家</button>
                        <a class="btn btn-outline-secondary" href="index.html">继续浏览</a>
                    </div>
                </div>
            </div>
        `;
    } catch (error) {
        detailShell.innerHTML = `<div class="detail-content"><h1 class="h4">${escapeHtml(error.message)}</h1><a class="btn btn-outline-secondary mt-3" href="index.html">返回列表</a></div>`;
    }
}

function showContactSeller(product) {
    const oldModal = document.getElementById('contactSellerModal');
    if (oldModal) {
        oldModal.remove();
    }

    document.body.insertAdjacentHTML('beforeend', `
        <div class="modal fade" id="contactSellerModal" tabindex="-1" aria-hidden="true">
            <div class="modal-dialog modal-dialog-centered">
                <div class="modal-content contact-modal">
                    <div class="modal-header">
                        <h2 class="modal-title h5 fw-bold">联系卖家</h2>
                        <button class="btn-close" type="button" data-bs-dismiss="modal" aria-label="关闭"></button>
                    </div>
                    <div class="modal-body">
                        <div class="contact-product mb-3">
                            <img src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.title)}">
                            <div>
                                <div class="fw-bold">${escapeHtml(product.title)}</div>
                                <div class="text-danger fw-bold">¥${formatPrice(product.price)}</div>
                            </div>
                        </div>
                        <div class="meta-grid">
                            <div class="meta-item"><small>卖家</small><strong>${escapeHtml(product.seller)}</strong></div>
                            <div class="meta-item"><small>联系方式</small><strong id="sellerContactText">${escapeHtml(product.contact)}</strong></div>
                            <div class="meta-item"><small>交易地点</small><strong>${escapeHtml(product.location)}</strong></div>
                            <div class="meta-item"><small>发布时间</small><strong>${escapeHtml(product.createdAt)}</strong></div>
                        </div>
                        <div class="mt-3">
                            <label class="form-label fw-semibold" for="contactMessageText">站内消息</label>
                            <textarea class="form-control" id="contactMessageText" rows="3" placeholder="例如：你好，这个商品还在吗？"></textarea>
                        </div>
                        <div class="alert alert-success d-none mt-3 mb-0" id="copyContactAlert">联系方式已复制</div>
                        <div class="alert d-none mt-3 mb-0" id="sendMessageAlert"></div>
                    </div>
                    <div class="modal-footer">
                        <button class="btn btn-outline-secondary" type="button" data-bs-dismiss="modal">关闭</button>
                        <button class="btn btn-success" type="button" onclick="copySellerContact()">复制联系方式</button>
                        <button class="btn btn-success" type="button" onclick="sendSellerMessage(${product.id}, ${product.sellerId})">发送站内消息</button>
                    </div>
                </div>
            </div>
        </div>
    `);

    new bootstrap.Modal(document.getElementById('contactSellerModal')).show();
}

async function sendSellerMessage(productId, receiverId) {
    const alertBox = document.getElementById('sendMessageAlert');
    const content = document.getElementById('contactMessageText').value.trim();
    alertBox.className = 'alert d-none mt-3 mb-0';
    try {
        const body = new URLSearchParams();
        body.set('productId', productId);
        body.set('receiverId', receiverId);
        body.set('content', content);
        const response = await fetch('api/messages', {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body
        });
        const data = await response.json();
        if (response.status === 401) {
            window.location.href = 'login.html';
            return;
        }
        if (!response.ok) {
            throw new Error(data.error || '发送失败');
        }
        alertBox.className = 'alert alert-success mt-3 mb-0';
        alertBox.textContent = data.message || '消息已发送';
        document.getElementById('contactMessageText').value = '';
    } catch (error) {
        alertBox.className = 'alert alert-danger mt-3 mb-0';
        alertBox.textContent = error.message;
    }
}

async function copySellerContact() {
    const text = document.getElementById('sellerContactText').textContent;
    const alertBox = document.getElementById('copyContactAlert');
    try {
        if (navigator.clipboard && window.isSecureContext) {
            await navigator.clipboard.writeText(text);
        } else {
            const input = document.createElement('input');
            input.value = text;
            document.body.appendChild(input);
            input.select();
            document.execCommand('copy');
            input.remove();
        }
        alertBox.classList.remove('d-none');
    } catch (error) {
        alertBox.className = 'alert alert-warning mt-3 mb-0';
        alertBox.textContent = '复制失败，请手动复制联系方式';
    }
}

function updatePriceText() {
    const min = Number(document.getElementById('minPriceRange').value);
    const max = Number(document.getElementById('maxPriceRange').value);
    document.getElementById('priceText').textContent = `¥${min} - ${max >= 3000 ? '¥3000+' : `¥${max}`}`;
}

function normalizePriceRange(changed) {
    const minRange = document.getElementById('minPriceRange');
    const maxRange = document.getElementById('maxPriceRange');
    const min = Number(minRange.value);
    const max = Number(maxRange.value);
    if (changed === 'min' && min > max) {
        maxRange.value = String(min);
    }
    if (changed === 'max' && max < min) {
        minRange.value = String(max);
    }
    updatePriceText();
}

function debounce(callback, delay) {
    window.clearTimeout(debounceTimer);
    debounceTimer = window.setTimeout(callback, delay);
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
