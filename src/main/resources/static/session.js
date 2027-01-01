// Keep session credentials in the browser's HttpOnly cookie. Only the CSRF token goes into JS.
const accountChanges = new BroadcastChannel('devintel-auth');
let csrfToken;
let lastInteraction = Date.now();
for (const event of ['pointerdown', 'keydown', 'scroll']) {
  window.addEventListener(
    event,
    () => {
      lastInteraction = Date.now();
    },
    { passive: true },
  );
}

// Background monitoring must not keep an abandoned session alive.
function sessionIsActive() {
  return Date.now() - lastInteraction < 60000;
}

function leaveWorkspace() {
  sessionStorage.removeItem('devintel-label');
  sessionStorage.removeItem('devintel-revision');
  location.replace('/login.html');
}

accountChanges.onmessage = leaveWorkspace;
window.addEventListener('pageshow', (event) => {
  if (event.persisted) location.reload();
});

async function writeHeaders() {
  if (!csrfToken) {
    const response = await fetch('/auth/csrf', { cache: 'no-store' });
    if (!response.ok) throw Error('Refresh DevIntel and sign in again.');
    csrfToken = await response.json();
  }
  return { [csrfToken.headerName]: csrfToken.token };
}

document.querySelector('#logout').onclick = async () => {
  try {
    csrfToken = null;
    const response = await fetch('/auth/logout', { method: 'POST', headers: await writeHeaders() });
    if (response.status !== 204) {
      throw Error();
    }
    accountChanges.postMessage('changed');
    leaveWorkspace();
  } catch {
    notify('Could not sign out. Check the server and try again.');
  }
};

async function request(path, body, method = 'POST') {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), method === 'GET' ? 15000 : 210000);
  try {
    const headers = method === 'GET' ? {} : await writeHeaders();
    const upload = body instanceof FormData;
    if (body && !upload) headers['Content-Type'] = 'application/json';
    const response = await fetch('/api/' + path, {
      method,
      headers,
      signal: controller.signal,
      cache: 'no-store',
      body: upload ? body : body ? JSON.stringify(body) : undefined,
    });
    if (response.status === 401 || response.status === 403) {
      leaveWorkspace();
      throw Error('Please sign in again.');
    }
    if (response.ok && method === 'DELETE') return;
    const data = await response.json().catch((error) => {
      if (error.name === 'AbortError') throw error;
      throw Error(
        'Unexpected server response (HTTP ' + response.status + '). Check the application log.',
      );
    });
    if (!response.ok) throw Error(data.detail || 'Request failed (HTTP ' + response.status + ')');
    return data;
  } catch (error) {
    if (error.name === 'AbortError')
      throw Error('Request timed out. Check the service before retrying.');
    if (error instanceof TypeError)
      throw Error('Cannot reach DevIntel. Check that Spring Boot is running and try again.');
    throw error;
  } finally {
    clearTimeout(timeout);
  }
}
