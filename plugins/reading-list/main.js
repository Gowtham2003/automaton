const { clear } = atm.context.settings;
const { url, text } = atm.context.trigger;
let list = await atm.storage.get('list', []);
const shared = url || text;

if (shared) {
  if (!list.includes(shared)) list.push(shared);
  await atm.storage.set('list', list);
  atm.notify.toast(`Saved. ${list.length} in the list`);
} else if (list.length === 0) {
  atm.notify.toast('The list is empty. Share a link to this to add it');
} else {
  await atm.clipboard.copy(list.join('\n'));
  atm.notify.toast(`Copied ${list.length} from the list`);
  if (clear) {
    list = [];
    await atm.storage.delete('list');
  }
}

console.log(`${list.length} in the list`);
atm.widget.set(`${list.length} to read`);
