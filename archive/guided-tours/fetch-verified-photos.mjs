// Explicit maintainer-only photo import; never invoked by the app or ordinary build.
// Node 20+. Run from repository root: node archive/guided-tours/fetch-verified-photos.mjs
import {readFile,writeFile,mkdir} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {dirname,join} from 'node:path';
import {fileURLToPath} from 'node:url';
const root=dirname(fileURLToPath(import.meta.url));
const manifest=JSON.parse(await readFile(join(root,'media-sources.json'),'utf8'));
const dir=join(root,'photos'); await mkdir(dir,{recursive:true});
const inventory=[];
const headers={'User-Agent':'AbyssME-museum-photo-import/1.0 (https://github.com/EriArk/JavaEmulator; maintainer photo archival)'};
async function checkedFetch(url){
  const r=await fetch(url,{headers,redirect:'follow',signal:AbortSignal.timeout(30000)});
  if(!r.ok)throw new Error('HTTP '+r.status+' '+url);
  return r;
}
for(const [id,record] of Object.entries(manifest.exhibits)){
  const p=record.preferredPhoto;
  if(!p?.rightsPageChecked || !p.file)continue;
  // Query exact Commons title, not a free-text search. Do not accept changed license/author silently.
  const api=new URL('https://commons.wikimedia.org/w/api.php');
  api.search=new URLSearchParams({action:'query',format:'json',titles:'File:'+p.file,prop:'imageinfo',iiprop:'url|sha1|mime|extmetadata',iiurlwidth:'960'}).toString();
  const data=await (await checkedFetch(api)).json();
  const page=Object.values(data.query?.pages||{})[0];
  const info=page?.imageinfo?.[0];
  if(!info)throw new Error('Missing exact source: '+p.file);
  const metadata=info.extmetadata||{};
  const short=metadata.LicenseShortName?.value||'';
  const usage=metadata.UsageTerms?.value||'';
  const rights=short+' '+usage;
  if(p.license==='CC0-1.0' ? !/CC0/i.test(rights) : !/public domain/i.test(rights))throw new Error('License mismatch, review manually: '+p.file+' / '+rights);
  const artist=metadata.Artist?.value||'';
  const normalizedArtist=artist.replace(/<[^>]*>/g,' ').toLowerCase().replace(/\s+/g,' ');
  const authorToken=p.author==='Xjanp70 at Czech Wikipedia'?'xjanp70':p.author.toLowerCase();
  if(!normalizedArtist.includes(authorToken))throw new Error('Author mismatch, review manually: '+p.file);
  const url=info.thumburl||info.url;
  if(!['upload.wikimedia.org','thumb.wikimedia.org'].includes(new URL(url).hostname))throw new Error('Unexpected image host');
  const r=await checkedFetch(url);
  const bytes=Buffer.from(await r.arrayBuffer());
  const mime=r.headers.get('content-type')||'';
  const jpg=bytes[0]===0xff&&bytes[1]===0xd8&&bytes[2]===0xff;
  const png=bytes.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]));
  if(bytes.length<1024||bytes.length>8*1024*1024||(!jpg&&!png)||!mime.startsWith('image/'))throw new Error('Invalid photo bytes '+p.file);
  const name=id+(jpg?'.jpg':'.png');
  await writeFile(join(dir,name),bytes);
  inventory.push({id,path:'photos/'+name,subject:p.subject,author:p.author,license:p.license,sourcePage:p.page,originalFile:info.url,downloadedFile:url,commonsOriginalSha1:info.sha1,sha256:createHash('sha256').update(bytes).digest('hex'),sourceMetadata:{license:short,usage,artist,licenseUrl:metadata.LicenseUrl?.value||null},modifications:info.thumburl?'Wikimedia resized derivative, no further edits':'Original bytes, no edits'});
  console.log('Imported',id,name,bytes.length);
}
await writeFile(join(dir,'credits.json'),JSON.stringify({schemaVersion:1,photos:inventory},null,2)+'\n');
console.log('Imported '+inventory.length+' independently selected photo files. Review provenance and commit the actual images/credits before offline packaging.');
