// Run after the local web and signed Android builds. The release key stays off CI.
import {createHash, createPublicKey, sign, verify} from "node:crypto";
import {readFileSync, readdirSync, writeFileSync} from "node:fs";
import {homedir} from "node:os";
import {join} from "node:path";
import assert from "node:assert/strict";

const manifest = readFileSync("AndroidManifest.xml","utf8");
const revision = Number(manifest.match(/android:versionCode="(\d+)"/)[1]);
const version = manifest.match(/android:versionName="(\d+\.\d+\.\d+)"/)[1];
const project = readFileSync("ios/SteelOutpost.xcodeproj/project.pbxproj","utf8");
assert.ok(project.includes("CURRENT_PROJECT_VERSION = "+revision+";"),"Align Apple build number with Android versionCode");
const key = readFileSync(join(process.env.OUTPOST_KEYS || join(homedir(),".local/share/steeloutpost/signing"),"updates.pem"));
const pub = createPublicKey(key).export({type:"spki",format:"der"}).toString("base64");
for (const path of ["ios/App/GameUpdates.swift","android/com/steeloutpost/game/GameUpdates.java"])
  assert.ok(readFileSync(path,"utf8").includes(pub),"Unexpected update signing key for "+path);

const files = {};
for (const entry of readdirSync("target/web",{recursive:true,withFileTypes:true})) {
  assert.ok(entry.isFile() || entry.isDirectory());
  if (entry.isDirectory()) continue;
  const path = join(entry.parentPath,entry.name).slice("target/web/".length);
  assert.match(path,/^(?:(?:assets|audio)\/)?[A-Za-z0-9_.-]+\.(?:html|js|wasm|webmanifest|png|proto|webp|wav)$/);
  files[path] = readFileSync("target/web/"+path,"base64");
}
for (const path of ["index.html","network.js","game.js","gpu.js","classes.wasm","rooms.js","relay.proto","protobuf.min.js"])
  assert.ok(files[path],path+" missing");
const web = Buffer.from(JSON.stringify(files));
const apk = readFileSync("build/SteelOutpost-"+version+".apk");
const hash = bytes => createHash("sha256").update(bytes).digest("base64");
assert.ok(web.length < 12*1024*1024 && apk.length < 32*1024*1024);
const body = Buffer.from(JSON.stringify({format:1,version,revision,web:hash(web),apk:hash(apk)}));
const sig = sign("sha256",body,key);
assert.ok(verify("sha256",body,createPublicKey(key),sig));
writeFileSync("build/game.json",web);
writeFileSync("build/mobile.json",JSON.stringify({body:body.toString("base64"),signature:sig.toString("base64")}));
console.log("Signed mobile release",version,revision,Object.keys(files).length,"game files");
