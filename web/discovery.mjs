// Optional LAN-only helper. Advertise the local relay without enumerating other hosts.
import multicastDNS from "multicast-dns";
import {isIPv4} from "node:net";
const ip=process.env.LISTEN_HOST;
if (!isIPv4(ip) || ip.startsWith("127.")) throw new Error("Set LISTEN_HOST to the local relay's LAN IPv4 address");
const name="steeloutpost.local";
const dns=multicastDNS({interface:ip,bind:"0.0.0.0"});
const record={name,type:"A",ttl:60,data:ip};
dns.on("query",({questions},remote)=>{
  if(!questions.some(q=>q.name.toLowerCase()===name && ["A","ANY"].includes(q.type))) return;
  dns.respond({answers:[record]},remote.port===5353 ? undefined : remote);
});
dns.on("ready",()=>dns.respond({answers:[record]}));
process.on("SIGTERM",()=>dns.destroy());
