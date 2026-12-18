import assert from "node:assert/strict";
import fs from "node:fs";
import test from "node:test";

const buildGradle = fs.readFileSync("app/build.gradle.kts", "utf8");
const ciWorkflow = fs.readFileSync(".github/workflows/ci.yml", "utf8");
const workflow = fs.readFileSync(".github/workflows/release.yml", "utf8");
const workflows = [
  ["release", workflow],
  ["CI", ciWorkflow],
];
const permittedActions = new Set([
  "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1",
  "actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880",
  "gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c",
  "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9",
]);

function steps(contents) {
  return contents
    .split(/(?=^ {6}- name: )/m)
    .filter((block) => block.startsWith("      - name: "))
    .map((block) => ({
      name: block.match(/^ {6}- name:\s*([^\r\n]+)/m)?.[1] ?? "unnamed",
      uses: block.match(/^\s*uses:\s*([^\s#]+)/m)?.[1],
      block,
    }));
}

function step(name) {
  const found = steps(workflow).find((candidate) => candidate.name === name);
  assert.ok(found, `release step "${name}" is missing`);
  return found.block;
}

test("every workflow pins actions to reviewed commits and keeps no checkout credentials", () => {
  for (const [name, contents] of workflows) {
    for (const action of steps(contents).filter((candidate) => candidate.uses)) {
      assert.ok(permittedActions.has(action.uses), `${name}: ${action.name} uses unpinned ${action.uses}`);
      if (action.uses.startsWith("actions/checkout@")) {
        assert.match(action.block, /persist-credentials:\s*false/, `${name}: checkout must not keep credentials`);
      }
    }
  }
});

test("releases run only for v tags, by the repository owner", () => {
  assert.match(workflow, /^on:\s*\r?\n\s+push:\s*\r?\n\s+tags:\s*\r?\n\s+- "v\*"/m);
  assert.doesNotMatch(workflow, /workflow_dispatch/);
  assert.match(workflow, /^permissions:\s*\r?\n\s+contents:\s*read/m);
  assert.match(workflow, /contents:\s*write/);
  assert.match(step("Only the maintainer may release"), /github\.actor[^\n]*!=[^\n]*github\.repository_owner/);
});

test("the tag must match the source version and release notes must exist", () => {
  const block = step("Read version and check the tag and release notes");
  assert.match(block, /"\$GITHUB_REF_NAME" != "v\$VERSION_NAME"/);
  assert.match(block, /docs\/release-notes\/\$\{VERSION_NAME\}\.md/);
});

test("the keystore exists only while the signed build runs", () => {
  assert.match(step("Build the signed APK"), /trap cleanup EXIT/);
  const remove = step("Remove keystore");
  assert.match(remove, /if:\s*always\(\)/);
  assert.match(remove, /rm -f app\/release-keystore\.jks/);
});

test("the APK is checked against this app's package and the maintainer's certificate", () => {
  const applicationId = buildGradle.match(/applicationId = "([^"]+)"/)?.[1];
  assert.ok(applicationId);
  assert.match(workflow, new RegExp(`PACKAGE_ID: ${applicationId.replaceAll(".", "\\.")}`));
  const verify = step("Name and verify the APK");
  assert.match(verify, /official-signing-certificate\.sha256/);
  assert.match(verify, /\^\[0-9a-f\]\{64\}\$/);
  assert.match(verify, /bash scripts\/release\/verify-apk\.sh/);
});

test("the release carries the versioned APK, its checksum and the stable SvagaTV.apk", () => {
  assert.match(workflow, /apk_name=SvagaTV-\$VERSION_NAME\.apk/);
  assert.match(step("Checksums and the stable download name"), /cp "\$APK" SvagaTV\.apk/);
  const publish = step("Publish the GitHub Release");
  for (const asset of ['"release-bundle/$APK"', '"release-bundle/$APK.sha256"', '"release-bundle/SvagaTV.apk"']) {
    assert.ok(publish.includes(asset), `missing asset ${asset}`);
  }
  // releases/latest (in-app updater, stable link) ignores prereleases.
  assert.doesNotMatch(publish, /--prerelease/);
  assert.match(publish, /--verify-tag/);
});

test("nothing points at the projects this fork came from", () => {
  assert.doesNotMatch(workflow, /tzii|ThystTV|com\.tzii/);
});
