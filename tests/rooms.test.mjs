import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { runInNewContext } from "node:vm";

function client(search, localGames) {
  const elements = { "#address": {}, "#error": {}, "#dismiss": {}, "#lan": { close() {} } };
  const window = {
    document: { querySelector: key => elements[key] },
    location: { protocol: "https:", host: "play.example", search },
    localGames,
  };
  runInNewContext(readFileSync("web/static/rooms.js", "utf8"), window);
  return {
    rooms: window.rooms,
    submit(value) {
      elements["#address"].value = value;
      elements["#lan"].onsubmit({ preventDefault() {} });
      return window.rooms.address;
    },
  };
}

test("explicit WAN or LAN overrides discovery and HTTPS uses secure sockets", () => {
  assert.equal(client("?wan", true).rooms.lan, false);
  assert.equal(client("?lan", false).rooms.lan, true);
  assert.equal(client("", true).rooms.lan, true);
  assert.equal(client("", false).rooms.url, "wss://play.example/ws");
});

test("manual LAN entry rejects malformed or public addresses without replacing the saved IP", () => {
  const { submit } = client("?lan", true);
  for (const ip of ["10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.0.2"]) {
    assert.equal(submit(" "+ip+" "), ip);
  }
  for (const ip of ["172.32.0.1", "172.15.0.1", "10.1.2", "10.1.2.256", "10.01.2.3", "8.8.8.8"]) {
    assert.equal(submit(ip), "192.168.0.2");
  }
});
