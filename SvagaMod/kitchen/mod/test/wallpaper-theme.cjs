// node kitchen/mod/test/wallpaper-theme.cjs
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../../retwitch-patches/resources/retwitch-rn.js'), 'utf8');

function loadThemes(wallpaper, blackBackground = false) {
    const context = {__retwitchRn: {wallpaper, blackBackground}};
    vm.runInNewContext(source, context);
    context.__d = (factory, exports) => factory(null, null, null, null, {exports});
    const stock = () => ({colors: {backgroundBase: '#18181b', textBase: '#efeff1', textLive: '#eb0400', fillBrand: '#9147ff', textLink: '#ffffff', backgroundTagUnselected: '#9147ff', borderTag: '#9147ff', backgroundTagActive: '#9147ff'}});
    const themes = {darkTheme: stock(), lightTheme: stock(), overlayTheme: stock(), commonColors: {}};
    context.__d(() => {}, themes);
    return themes;
}
const palette = {neutral1_900: '#211a21', neutral1_50: '#f2eef2', accent1_200: '#b8e3cc', neutral2_700: '#514651', neutral2_100: '#e9dce9', neutral2_600: '#685d68', neutral2_300: '#bfb2bf', accent1_800: '#193e2c', accent1_100: '#d4f4df'};
const patched = loadThemes(palette);
assert.equal(patched.darkTheme.colors.backgroundBase, palette.neutral1_900);
assert.equal(patched.lightTheme.colors.backgroundBase, palette.neutral1_50);
assert.equal(patched.darkTheme.colors.textBase, palette.neutral1_50);
assert.equal(patched.lightTheme.colors.textBase, palette.neutral1_900);
assert.equal(patched.darkTheme.colors.textLive, '#eb0400');
assert.equal(patched.overlayTheme.colors.backgroundBase, '#18181b');
assert.equal(patched.overlayTheme.colors.fillBrand, palette.accent1_200);
assert.equal(patched.overlayTheme.colors.textLink, '#ffffff');
assert.equal(loadThemes(null).overlayTheme.colors.fillBrand, '#9147ff');
assert.equal(loadThemes(null).darkTheme.colors.backgroundBase, '#18181b');
for (const colours of [null, palette]) {
    const black = loadThemes(colours, true);
    assert.equal(black.darkTheme.colors.backgroundBase, '#000000');
    assert.equal(black.overlayTheme.colors.backgroundBase, '#18181b');
    assert.equal(black.lightTheme.colors.backgroundBase, colours ? palette.neutral1_50 : '#18181b');
    assert.equal(black.darkTheme.colors.fillBrand, loadThemes(colours).darkTheme.colors.fillBrand);
}
for (const [name, bg, border, selected] of [
    ['darkTheme', palette.neutral2_700, palette.neutral2_600, palette.accent1_800],
    ['lightTheme', palette.neutral2_100, palette.neutral2_300, palette.accent1_100],
]) {
    assert.equal(patched[name].colors.backgroundTagUnselected, bg);
    assert.equal(patched[name].colors.borderTag, border);
    assert.equal(patched[name].colors.backgroundTagActive, selected);
    assert.equal(loadThemes(null)[name].colors.backgroundTagUnselected, '#9147ff');
}
const portal = fs.readFileSync(path.join(__dirname, '../src/tv/retwitch/mod/PortalPalette.java'), 'utf8');
for (const role of ['background-toggle-checked', 'border-toggle-checked-hover', 'border-toggle-checked-disabled',
    'background-toggle-checked-disabled', 'background-toggle-handle-checked-disabled'])
    assert.ok(portal.includes('--color-' + role + ':'), role);
assert.ok(portal.includes('!"https".equals(uri.getScheme())'));
assert.ok(portal.includes('!"m.twitch.tv".equals(uri.getEncodedAuthority())'));
assert.ok(portal.includes("location.origin!=='https://m.twitch.tv'"));
console.log('Wallpaper colours: both themes, stock overlay, status colours and opt-out OK');
