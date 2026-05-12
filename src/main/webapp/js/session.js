const SESSION_API = 'api/user/auth';

document.addEventListener('DOMContentLoaded', () => {
    renderUserNav();
});

async function renderUserNav() {
    const target = document.getElementById('userNav');
    if (!target) {
        return;
    }
    try {
        const response = await fetch(SESSION_API);
        const data = await response.json();
        if (data.loggedIn) {
            target.innerHTML = `
                <a class="nav-link text-success" href="profile">你好，${escapeSessionHtml(data.nickname)}</a>
                <button class="btn btn-outline-secondary btn-sm" type="button" id="logoutUserBtn">退出</button>
            `;
            document.getElementById('logoutUserBtn').addEventListener('click', logoutUser);
        } else {
            target.innerHTML = `
                <a class="nav-link" href="login.html">登录</a>
                <a class="btn btn-outline-success btn-sm" href="register.html">注册</a>
            `;
        }
    } catch (error) {
        target.innerHTML = '<a class="nav-link" href="login.html">登录</a>';
    }
}

async function logoutUser() {
    await fetch(SESSION_API, { method: 'DELETE' });
    renderUserNav();
}

function escapeSessionHtml(value) {
    return String(value || '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#039;');
}
