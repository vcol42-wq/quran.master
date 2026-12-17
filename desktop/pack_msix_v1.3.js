const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const desktopDir = __dirname;
const stagingDir = 'C:\\Users\\vcol4\\AppData\\Local\\Temp\\sabbeh_msix_staging';
const asarOutPath = path.join(stagingDir, 'app', 'resources', 'app.asar');
const manifestPath = path.join(stagingDir, 'AppxManifest.xml');
const distStoreDir = path.join(desktopDir, 'dist_store');
const outMsixPath = path.join(distStoreDir, 'Sabbeh_BiKhushue_v1.7_MicrosoftStore.msix');
const templateMsixPath = path.join(distStoreDir, 'Sabbeh_BiKhushue_v1.6_MicrosoftStore.msix');
const desktopCopyPath = 'C:\\Users\\vcol4\\OneDrive\\Desktop\\Sabbeh_BiKhushue_v1.7_MicrosoftStore.msix';
const makeAppxExe = 'C:\\Users\\vcol4\\AppData\\Local\\electron-builder\\Cache\\winCodeSign-2.6.0\\winCodeSign-2.6.0-5puky\\windows-10\\x64\\makeappx.exe';

const BLOCK_SIZE = 4 * 1024 * 1024; // 4MB

function computeIntegrity(buffer) {
  const fullHash = crypto.createHash('sha256').update(buffer).digest('hex');
  const blocks = [];
  if (buffer.length === 0) {
    blocks.push(crypto.createHash('sha256').update(Buffer.alloc(0)).digest('hex'));
  } else {
    for (let i = 0; i < buffer.length; i += BLOCK_SIZE) {
      const slice = buffer.subarray(i, Math.min(i + BLOCK_SIZE, buffer.length));
      blocks.push(crypto.createHash('sha256').update(slice).digest('hex'));
    }
  }
  return {
    algorithm: 'SHA256',
    hash: fullHash,
    blockSize: BLOCK_SIZE,
    blocks
  };
}

let currentOffset = 0n;
const fileBuffers = [];

function addFileEntry(fullPath) {
  const buf = fs.readFileSync(fullPath);
  const entry = {
    size: buf.length,
    offset: currentOffset.toString(),
    integrity: computeIntegrity(buf)
  };
  currentOffset += BigInt(buf.length);
  fileBuffers.push(buf);
  return entry;
}

function buildDirTree(dirPath) {
  const filesObj = {};
  const entries = fs.readdirSync(dirPath, { withFileTypes: true });
  for (const ent of entries) {
    const full = path.join(dirPath, ent.name);
    if (ent.isDirectory()) {
      filesObj[ent.name] = { files: buildDirTree(full) };
    } else if (ent.isFile()) {
      filesObj[ent.name] = addFileEntry(full);
    }
  }
  return filesObj;
}

console.log('1. Packing application files into app.asar...');
if (!fs.existsSync(manifestPath)) {
  const sourceTemplate = fs.existsSync(outMsixPath) ? outMsixPath : (fs.existsSync(templateMsixPath) ? templateMsixPath : null);
  if (sourceTemplate) {
    console.log('   Restoring MSIX staging template from:', sourceTemplate);
    fs.mkdirSync(stagingDir, { recursive: true });
    execFileSync(makeAppxExe, ['unpack', '/p', sourceTemplate, '/d', stagingDir, '/o'], { stdio: 'inherit' });
  }
}
const rootFiles = {};
for (const dirName of ['assets', 'src']) {
  const dp = path.join(desktopDir, dirName);
  if (fs.existsSync(dp)) {
    rootFiles[dirName] = { files: buildDirTree(dp) };
  }
}
for (const fileName of ['main.js', 'preload.js', 'package.json']) {
  const fp = path.join(desktopDir, fileName);
  if (fs.existsSync(fp)) {
    rootFiles[fileName] = addFileEntry(fp);
  }
}

const headerJsonStr = JSON.stringify({ files: rootFiles });
const headerJsonBuf = Buffer.from(headerJsonStr, 'utf8');
const u3 = headerJsonBuf.length;
const paddedJsonLen = Math.ceil(u3 / 4) * 4;
const u2 = paddedJsonLen + 4;
const u1 = u2 + 4;
const u0 = 4;

const headerBuf = Buffer.alloc(16 + paddedJsonLen, 0);
headerBuf.writeUInt32LE(u0, 0);
headerBuf.writeUInt32LE(u1, 4);
headerBuf.writeUInt32LE(u2, 8);
headerBuf.writeUInt32LE(u3, 12);
headerJsonBuf.copy(headerBuf, 16);

const fd = fs.openSync(asarOutPath, 'w');
fs.writeSync(fd, headerBuf);
for (const b of fileBuffers) {
  fs.writeSync(fd, b);
}
fs.closeSync(fd);

console.log('   app.asar written successfully:', fs.statSync(asarOutPath).size, 'bytes');

console.log('2. Updating AppxManifest.xml to Version 1.7.0.0...');
let manifestXml = fs.readFileSync(manifestPath, 'utf8');
manifestXml = manifestXml.replace(/Version="[0-9.]+"/, 'Version="1.7.0.0"');
fs.writeFileSync(manifestPath, manifestXml, 'utf8');

// Remove old AppxBlockMap.xml or [Content_Types].xml if present so makeappx regenerates them cleanly
for (const oldMeta of ['AppxBlockMap.xml', '[Content_Types].xml', 'AppxSignature.p7x']) {
  const p = path.join(stagingDir, oldMeta);
  if (fs.existsSync(p)) {
    fs.unlinkSync(p);
  }
}

if (!fs.existsSync(distStoreDir)) {
  fs.mkdirSync(distStoreDir, { recursive: true });
}
if (fs.existsSync(outMsixPath)) {
  fs.unlinkSync(outMsixPath);
}

console.log('3. Running Microsoft MakeAppx Tool to build Sabbeh_BiKhushue_v1.7_MicrosoftStore.msix...');
execFileSync(makeAppxExe, ['pack', '/d', stagingDir, '/p', outMsixPath, '/o'], { stdio: 'inherit' });

console.log('4. Copying MSIX package to Desktop...');
fs.copyFileSync(outMsixPath, desktopCopyPath);

const stat = fs.statSync(outMsixPath);
console.log('SUCCESS! Built MSIX package:', outMsixPath, 'Size:', (stat.size / (1024 * 1024)).toFixed(2), 'MB');
