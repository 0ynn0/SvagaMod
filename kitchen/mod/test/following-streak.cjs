// node kitchen/mod/test/following-streak.cjs
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../../retwitch-patches/resources/retwitch-rn.js'), 'utf8');
const create = (type, props, ...children) => ({type, props: {...props, children}});
const tag = create('stock streak', {testID: 'following-watch-streak-a', channelID: '23', rowDisplayed: true});
function contains(node, item) {
    return node === item || (Array.isArray(node) ? node.some(child => contains(child, item))
            : !!(node && node.props) && contains(node.props.children, item));
}
for (const previewSize of [1, 2]) {
    const context = {__retwitchRn: {previewSize}};
    vm.runInNewContext(source, context);
    context.__d = (factory, exports) => factory(null, null, null, null, {exports});
    const load = exports => context.__d(() => {}, exports);
    load({memo: f => f, useState() {}, useEffect() {}, createElement: create});
    load({AppRegistry: {}, Pressable: 'button', View: 'view', Text: 'text', Image: 'image'});
    const onLayout = () => {};
    const mod = {FollowingChannelRow: ({eligible}) => create('row', {onLayout},
            create('info', {}, eligible ? tag : create('stock tags', {testID: 'following-tags-a'})))};
    load(mod);
    for (const eligible of [true, false]) {
        const card = mod.FollowingChannelRow({eligible, stream: {broadcaster: {login: 'a', id: '23'}}});
        const rendered = card.type(card.props);
        assert.equal(rendered.props.onLayout, onLayout);
        assert.equal(contains(rendered, tag), eligible);
    }
}
console.log('Following streak: both preview sizes preserve the native tag and its visibility tracking');
