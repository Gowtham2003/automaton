const project = atm.context.settings.project.trim()
  .replace(/^(https?:\/\/)?(www\.)?github\.com\//i, '')
  .replace(/[?#].*$/, '')
  .split('/').slice(0, 2).join('/')
  .replace(/\.git$/, '');
if (!/^[\w.-]+\/[\w.-]+$/.test(project)) throw new Error('Enter the project as owner/name');

// The phone may still be connecting when the alarm wakes it
const response = await atm.http.get(`https://api.github.com/repos/${project}/releases/latest`, {
  attempts: 3, throwOnError: false
});
if (response.status === 404) throw new Error(`${project} wasn't found, or has no releases`);
if (!response.ok) throw new Error(`GitHub answered ${response.status}`);

const { tag_name: version } = response.json();
const name = project.split('/')[1];
const saved = await atm.storage.get('latest', {});
// The first look only remembers the version
if (saved.project === project && saved.version !== version) atm.notify.show(`${name} ${version} is out`, { text: project });
await atm.storage.set('latest', { project, version });

console.log(`${project}: ${version}`);
atm.widget.set(`${name} ${version}`);
if (atm.context.trigger.type === 'manual') atm.notify.toast(`${name} ${version}`);
