const USER_AUTH_API = 'api/user/auth';
let usernameTimer;
let usernameCanRegister = false;

document.addEventListener('DOMContentLoaded', () => {
    const loginForm = document.getElementById('loginForm');
    const registerForm = document.getElementById('registerForm');
    const loginUsername = document.getElementById('loginUsername');
    const registerUsername = document.getElementById('registerUsername');

    if (loginUsername) {
        loginUsername.addEventListener('input', () => debounceUsernameCheck(loginUsername.value, 'login'));
        loginUsername.addEventListener('blur', () => checkUsername(loginUsername.value, 'login'));
    }
    if (registerUsername) {
        registerUsername.addEventListener('input', () => debounceUsernameCheck(registerUsername.value, 'register'));
        registerUsername.addEventListener('blur', () => checkUsername(registerUsername.value, 'register'));
    }
    if (loginForm) {
        loginForm.addEventListener('submit', login);
    }
    if (registerForm) {
        registerForm.addEventListener('submit', register);
    }
});

function debounceUsernameCheck(username, mode) {
    window.clearTimeout(usernameTimer);
    usernameTimer = window.setTimeout(() => checkUsername(username, mode), 300);
}

async function checkUsername(username, mode) {
    const hint = document.getElementById('usernameHint');
    const submitBtn = document.getElementById('registerSubmitBtn');
    usernameCanRegister = false;
    if (!username.trim()) {
        setHint(hint, mode === 'register' ? '支持 3-20 位字母、数字或下划线。' : '输入用户名后会自动检查账号是否存在。', 'muted');
        if (submitBtn) submitBtn.disabled = false;
        return;
    }

    try {
        const response = await fetch(`${USER_AUTH_API}/check?username=${encodeURIComponent(username.trim())}`);
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '检查失败');
        }
        if (mode === 'register') {
            usernameCanRegister = data.valid && !data.exists;
            setHint(hint, data.message, usernameCanRegister ? 'success' : 'danger');
            if (submitBtn) submitBtn.disabled = !usernameCanRegister;
        } else {
            setHint(hint, data.exists ? '账号存在，可以输入密码登录。' : '账号不存在，请先注册。', data.exists ? 'success' : 'danger');
        }
    } catch (error) {
        setHint(hint, error.message, 'danger');
    }
}

async function login(event) {
    event.preventDefault();
    const alertBox = document.getElementById('authAlert');
    hideAlert(alertBox);
    try {
        const response = await fetch(USER_AUTH_API, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: new URLSearchParams(new FormData(event.target))
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '登录失败');
        }
        showAlert(alertBox, `登录成功，欢迎 ${data.nickname || ''}`, 'success');
        setTimeout(() => {
            window.location.href = redirectTarget();
        }, 600);
    } catch (error) {
        showAlert(alertBox, error.message, 'danger');
    }
}

async function register(event) {
    event.preventDefault();
    const alertBox = document.getElementById('authAlert');
    hideAlert(alertBox);
    await checkUsername(document.getElementById('registerUsername').value, 'register');
    if (!usernameCanRegister) {
        showAlert(alertBox, '请先填写可用用户名。', 'danger');
        return;
    }

    try {
        const response = await fetch(`${USER_AUTH_API}/register`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: new URLSearchParams(new FormData(event.target))
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || '注册失败');
        }
        showAlert(alertBox, `注册成功，欢迎 ${data.nickname || ''}`, 'success');
        setTimeout(() => {
            window.location.href = redirectTarget();
        }, 700);
    } catch (error) {
        showAlert(alertBox, error.message, 'danger');
    }
}

function setHint(element, message, type) {
    element.textContent = message;
    element.className = `form-text text-${type === 'muted' ? 'secondary' : type}`;
}

function showAlert(element, message, type) {
    element.className = `alert alert-${type}`;
    element.textContent = message;
}

function hideAlert(element) {
    element.className = 'alert d-none';
    element.textContent = '';
}

function redirectTarget() {
    const value = new URLSearchParams(window.location.search).get('redirect');
    if (value === 'publish') {
        return 'publish';
    }
    if (value === 'profile') {
        return 'profile';
    }
    return 'index.html';
}
