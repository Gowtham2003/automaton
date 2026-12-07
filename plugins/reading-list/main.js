const { clear } = context.settings;
const { url, text } = context.data;
let list = JSON.parse(await storage.get('list') || '[]');
const shared = url || text;

if (shared) {
  if (!list.includes(shared)) list.push(shared);
  await storage.set('list', JSON.stringify(list));
  toast(`Saved. ${list.length} in the list`);
} else if (list.length === 0) {
  toast('The list is empty. Share a link to this to add it');
} else {
  copyText(list.join('\n'));
  toast(`Copied ${list.length} from the list`);
  if (clear) {
    list = [];
    await storage.set('list', '[]');
  }
}

console.log(`${list.length} in the list`);
showOnWidget(`${list.length} to read`);
