const project = context.settings.project.trim()
  .replace(/^https?:\/\/(www\.)?github\.com\//i, '')
  .split('/').slice(0, 2).join('/')
  .replace(/\.git$/, '');
if (!/^[\w.-]+\/[\w.-]+$/.test(project)) throw new Error('Enter the project as owner/name');

let response;
// The phone may still be connecting when the alarm wakes it
for (let attempt = 0; attempt < 3; attempt++) {
  if (attempt > 0) await sleep(10000);
  response = await fetch(`https://api.github.com/repos/${project}/releases/latest`);
  if (!response.error) break;
}
if (response.error) throw new Error(response.error);
if (response.status === 404) throw new Error(`${project} wasn't found, or has no releases`);
if (!response.ok) throw new Error(`GitHub answered ${response.status}`);

const { tag_name: version } = JSON.parse(response.body);
const name = project.split('/')[1];
const saved = JSON.parse(await storage.get('latest') || '{}');
// The first look only remembers the version
if (saved.project === project && saved.version !== version) notify(`${name} ${version} is out`, project);
await storage.set('latest', JSON.stringify({ project, version }));

console.log(`${project}: ${version}`);
showOnWidget(`${name} ${version}`);
if (context.event === 'manual') toast(`${name} ${version}`);
