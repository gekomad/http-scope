async function copyCode(text) {
  if (navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return;
    } catch {
      // Some browsers restrict Clipboard API access for local pages.
    }
  }

  const previousFocus = document.activeElement;
  const field = document.createElement('textarea');
  field.className = 'copy-source';
  field.value = text;
  field.readOnly = true;
  document.body.append(field);

  try {
    field.select();
    if (!document.execCommand('copy')) {
      throw new Error('Clipboard copy failed');
    }
  } finally {
    field.remove();
    previousFocus?.focus({ preventScroll: true });
  }
}

for (const figure of document.querySelectorAll('figure.code')) {
  const caption = figure.querySelector('figcaption');
  const code = figure.querySelector('pre > code');
  if (!caption || !code) continue;

  const controls = document.createElement('span');
  controls.className = 'copy-controls';

  const status = document.createElement('span');
  status.setAttribute('role', 'status');

  const button = document.createElement('button');
  button.className = 'copy-button';
  button.type = 'button';
  button.title = 'Copy code';
  button.setAttribute('aria-label', 'Copy code');

  const icon = document.createElement('span');
  icon.className = 'copy-icon';
  icon.setAttribute('aria-hidden', 'true');
  button.append(icon);
  controls.append(status, button);
  caption.append(controls);

  let statusTimer;
  button.addEventListener('click', async () => {
    clearTimeout(statusTimer);
    status.textContent = '';
    try {
      await copyCode(code.textContent);
      status.textContent = 'Copied';
    } catch {
      status.textContent = 'Could not copy';
    }
    statusTimer = setTimeout(() => { status.textContent = ''; }, 2500);
  });
}
