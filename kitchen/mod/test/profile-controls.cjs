// node kitchen/mod/test/profile-controls.cjs
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../../retwitch-patches/resources/retwitch-rn.js'), 'utf8');
const element = (type, props, ...children) => ({type, props: children.length ? {...props, children: children.length === 1 ? children[0] : children} : props});
function boot(config, guard = true) {
    const context = {__retwitchRn: config};
    vm.runInNewContext(source, context);
    context.__d = (factory, exports) => factory(null, null, null, null, {exports});
    const load = exports => { context.__d(() => {}, exports); return exports; };
    for (const primitive of [undefined, null, 7, 'module value', true]) load(primitive);
    const barrel = {};
    for (const name of ['NestedHorizontalScrollGuard', 'ChannelProfileHeader', 'ChannelProfileHomeShelf', 'IconButton', 'ChannelProfileOverflowMenu']) {
        Object.defineProperty(barrel, name, {get() { throw Error('Do not invoke lazy exports'); }});
    }
    load(barrel);
    load({memo: x => x, useState: value => [value, () => {}], useEffect() {}, createElement: element,
        Children: {toArray: value => value == null ? [] : Array.isArray(value) ? value : [value]},
        isValidElement: x => !!x && !!x.type && !!x.props,
        cloneElement: (node, props, ...children) => ({...node, props: {...node.props, ...props,
            ...(children.length ? {children} : {})}})});
    load({AppRegistry: {}, Pressable: 'Pressable', View: 'View'});
    if (guard) load({NestedHorizontalScrollGuard: 'Guard'});
    return load;
}
const profile = {self: {follower: null}};
for (let mask = 0; mask < 8; mask++) {
    const config = {hideProfileFollow: !!(mask & 1), hideUnfollow: !!(mask & 2), hideProfileSubscribe: !!(mask & 4)};
    const load = boot(config);
    let following = false, calls = 0, presses = 0;
    const follow = () => element('View', {style: {flex: 1, maxWidth: '50%'}, children:
        element('FollowButton', {testID: 'channel-profile-follow-button', following, onPress: () => presses++})});
    const subscribe = element('View', {style: {flex: 1}, children:
        element('Button', {testID: 'channel-profile-subscribe-button', children: 'Subscribed', onPress: () => presses++})});
    let sheet = null, products = true;
    const actions = () => { calls++; return element('View', {children: [follow(), products ? subscribe : null, sheet]}); };
    const details = p => element('View', {children: ['bio', element(actions, {profile: p.profile})]});
    const original = p => element('View', {testID: p.own ? 'channel-profile-header-own' : 'channel-profile-header-other',
        children: ['avatar', details(p)]});
    const header = load({ChannelProfileHeader: original}).ChannelProfileHeader;
    const actionAt = tree => tree.props.children[1].props.children[1];
    let lastType;
    for (following of [false, true, false]) {
        const tree = header({profile});
        assert.equal(tree.props.children[0], 'avatar');
        assert.equal(tree.props.children[1].props.children[0], 'bio');
        const action = actionAt(tree);
        if (lastType) assert.equal(action.type, lastType); // no remount on optimistic follow updates
        lastType = action.type;
        const row = action.type(action.props);
        const hideFollow = following ? config.hideUnfollow : config.hideProfileFollow;
        if (hideFollow && config.hideProfileSubscribe) assert.equal(row, null);
        else {
            const kids = row.props.children;
            assert.equal(kids[0] === null, hideFollow);
            assert.equal(kids[1] === null, config.hideProfileSubscribe);
            if (!hideFollow && config.hideProfileSubscribe) assert.equal(kids[0].props.style[1].maxWidth, '100%');
            if (!config.hideProfileSubscribe) { assert.equal(kids[1], subscribe); kids[1].props.children.props.onPress(); }
        }
    }
    assert.equal(calls, 3); // original hooks run even when the entire action row is hidden
    sheet = element('SupportPanel', {active: true});
    const action = actionAt(header({profile}));
    const row = action.type(action.props);
    if (config.hideProfileFollow && config.hideProfileSubscribe) assert.equal(row, sheet);
    else assert.equal(row.props.children[2], sheet);
    products = false; sheet = null;
    const noProducts = actionAt(header({profile}));
    assert.equal(noProducts.type(noProducts.props) === null, config.hideProfileFollow);
    const own = header({profile, own: true});
    assert.equal(actionAt(own).type, actions);
    const unknown = element('View', {testID: 'channel-profile-header-other', children: []});
    const unknownHeader = boot(config)({ChannelProfileHeader: () => unknown}).ChannelProfileHeader;
    assert.equal(unknownHeader({profile}), unknown);
    assert.equal(presses, config.hideProfileSubscribe ? 0 : 3);
}
// Gift is a different native action; the RN Subscribed entry must not inherit that toggle.
{
    const original = p => p;
    assert.equal(boot({hideProfileGift: true})({ChannelProfileHeader: original}).ChannelProfileHeader, original);
}
for (const guard of [false, true]) for (const hidden of [false, true]) {
    const load = boot({hideProfileCategories: hidden}, guard);
    const onScroll = () => {}, ref = {};
    const title = element('Text', {children: 'Categories'});
    const scroll = element('ScrollView', {horizontal: true, ref, onScroll, children: ['one', 'two']});
    const tree = element('View', {testID: 'channel-profile-home-categories', children: [title, scroll]});
    const shelf = load({ChannelProfileHomeShelf: () => tree}).ChannelProfileHomeShelf;
    const result = shelf({testID: 'channel-profile-home-categories'});
    if (hidden) assert.equal(result, null);
    else {
        assert.equal(result.props.children[0], title);
        const child = result.props.children[1];
        if (guard) {
            assert.equal(child.type, 'Guard');
            assert.equal(child.props.forwardEdgeSwipes, false);
            assert.equal(child.props.children, scroll);
        } else assert.equal(child, scroll);
        assert.equal(scroll.props.ref, ref);
        assert.equal(scroll.props.onScroll, onScroll);
        assert.equal(tree.props.children[1], scroll); // do not mutate React's cached tree
    }
    assert.equal(shelf({testID: 'channel-profile-home-streamers'}) === null, false);
}
for (const favorites of [false, true]) for (let mask = 0; mask < 4; mask++) {
    const hideBack = !!(mask & 1), hideMenu = !!(mask & 2);
    const load = boot({hideProfileBack: hideBack, hideProfileMenu: hideMenu,
        hideLiveMute: true, hideLiveMore: true, favorites: favorites ? [] : undefined,
        text: {favorite: 'Add to favorites', unfavorite: 'Remove from favorites'}});
    const iconOriginal = props => element('OriginalIcon', props);
    const icon = load({IconButton: iconOriginal}).IconButton;
    let presses = 0;
    const props = {testID: 'channel-profile-back-button', onPress: () => presses++, style: {margin: 4}};
    const back = icon(props);
    if (hideBack) assert.equal(back, null);
    else { assert.equal(back.type, iconOriginal); assert.equal(back.props, props); back.props.onPress(); }
    assert.equal(presses, hideBack ? 0 : 1);
    for (const id of ['other-back-button', 'channel-profile-back-button-extra', 'channel-profile-overflow', 'player-back', 'clip-more-1']) {
        const props = {testID: id};
        const button = icon(props);
        assert.equal(button.type, iconOriginal);
        assert.equal(button.props, props);
    }
    for (const id of ['feed-mute-one', 'feed-more-one']) assert.equal(icon({testID: id}), null);
    load({IconStar: 'Star'}); load({IconStarHollow: 'StarHollow'}); load({OverflowMenuItem: 'MenuItem'});
    const child = element('StockMenuItem', {onPress: () => {throw Error('Do not perform account actions');}});
    const stock = element('OverflowMenu', {testID: 'channel-profile-overflow', children: [child]});
    let calls = 0;
    const original = () => {calls++; return stock;};
    const menu = load({ChannelProfileOverflowMenu: original}).ChannelProfileOverflowMenu;
    const result = menu({profile: {id: '1', login: 'zefir'}});
    assert.equal(calls, hideMenu ? 0 : 1);
    if (hideMenu) assert.equal(result, null);
    else if (favorites) {
        assert.equal(result.props.children[0].props.testID, 'retwitch-favorite');
        assert.equal(result.props.children[1], child);
    } else { assert.equal(menu, original); assert.equal(result, stock); }
    assert.equal(stock.props.children.length, 1); // favorites and hiding never mutate cached menu elements
}
{
    const original = () => {};
    assert.equal(boot({})({IconButton: original}).IconButton, original);
    assert.equal(boot({})({ChannelProfileOverflowMenu: original}).ChannelProfileOverflowMenu, original);
}
console.log('RN profile: action states, top controls, favorites, stable wrappers, layout and nested scrolling OK');
