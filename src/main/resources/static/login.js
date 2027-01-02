const form = document.querySelector('form');
const username = document.querySelector('#username');
const password = document.querySelector('#password');
const code = document.querySelector('#code');
const submit = document.querySelector('#submit');
const reveal = document.querySelector('#reveal');
const switchMode = document.querySelector('#switch');
const message = document.querySelector('#message');
let creating = false;

function showPassword(visible) {
  password.type = visible ? 'text' : 'password';
  reveal.textContent = visible ? 'Hide' : 'Show';
  reveal.setAttribute('aria-label', visible ? 'Hide password' : 'Show password');
}

function setRegistration(enabled) {
  creating = enabled;
  message.hidden = true;
  showPassword(false);
  password.value = code.value = '';
  password.autocomplete = creating ? 'new-password' : 'current-password';
  password.minLength = creating ? 12 : 1;
  username.pattern = creating ? '[a-zA-Z0-9][a-zA-Z0-9_.\\-]{2,39}' : '.*';
  username.title = creating
    ? 'Use 3–40 letters, digits, dots, underscores or hyphens. Start with a letter or digit.'
    : '';
  code.disabled = !creating;
  code.required = creating;
  document.querySelector('#invitation').hidden = !creating;
  document.querySelector('#rules').hidden = !creating;
  document.querySelector('#heading').textContent = creating
    ? 'Create your account'
    : 'Sign in to your workspace';
  document.querySelector('#prompt').textContent = creating
    ? 'Already have an account?'
    : 'New to DevIntel?';
  switchMode.textContent = creating ? 'Sign in' : 'Create account';
  submit.textContent = creating ? 'Create account' : 'Sign in';
  document.title = submit.textContent + ' · DevIntel';
  username.focus();
}

async function authenticate() {
  const tokenResponse = await fetch('/auth/csrf', { cache: 'no-store' });
  if (!tokenResponse.ok) throw Error('Refresh the page and try again.');
  const csrf = await tokenResponse.json();
  const headers = { [csrf.headerName]: csrf.token };
  const credentials = { username: username.value.trim(), password: password.value };

  if (creating) {
    const signup = await fetch('/auth/register', {
      method: 'POST',
      headers: { ...headers, 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...credentials, code: code.value.trim() }),
    });
    if (!signup.ok) {
      const problem = await signup.json().catch(() => ({}));
      throw Error(problem.detail || 'Could not create the account. Refresh and try again.');
    }
    setRegistration(false);
  }

  const login = await fetch('/auth/login', {
    method: 'POST',
    headers,
    body: new URLSearchParams(credentials),
  });
  if (login.status === 401) throw Error('Incorrect username or password.');
  if (login.status !== 204) throw Error('Sign-in failed. Refresh and try again.');
  new BroadcastChannel('devintel-auth').postMessage('changed');
  location.replace('/');
}

reveal.onclick = () => showPassword(password.type === 'password');
switchMode.onclick = () => setRegistration(!creating);
form.onsubmit = async (event) => {
  event.preventDefault();
  message.hidden = true;
  switchMode.disabled = submit.disabled = true;
  try {
    await authenticate();
  } catch (error) {
    message.textContent =
      error instanceof TypeError
        ? 'Cannot reach DevIntel. Check the server and try again.'
        : error.message;
    message.hidden = false;
    password.focus();
  } finally {
    switchMode.disabled = submit.disabled = false;
  }
};
