const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const desktopDir = __dirname;
const stagingDir = 'C:\\Users\\vcol4\\AppData\\Local\\Temp\\sabbeh_msix_staging';
const asarOutPath = path.join(stagingDir, 'app', 'resources', 'app.asar');
const manifestPath = path.join(stagingDir, 'AppxManifest.xml');
const distStoreDir = path.join(desktopDir, 'dist_store');
const outMsixPath = path.join(distStoreDir, 'Sabbeh_BiKhushue_v1.10_MicrosoftStore.msix');
const templateMsixPath = path.join(distStoreDir, 'Sabbeh_BiKhushue_v1.9_MicrosoftStore.msix');
const desktopCopyPath = 'C:\\Users\\vcol4\\OneDrive\\Desktop\\Sabbeh_BiKhushue_v1.10_MicrosoftStore.msix';
const electronZipPath = 'C:\\Users\\vcol4\\AppData\\Local\\electron\\Cache\\22d56d299f4f77de1115861f5b3e62ea6619e519a26019920dab91957adb6b86\\electron-v34.2.0-win32-x64.zip';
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
if (!fs.existsSync(manifestPath) || !fs.existsSync(path.dirname(asarOutPath))) {
  const sourceTemplate = [outMsixPath, templateMsixPath, desktopCopyPath].find(p => fs.existsSync(p)) || null;
  if (sourceTemplate) {
    console.log('   Restoring MSIX staging template from:', sourceTemplate);
    fs.mkdirSync(stagingDir, { recursive: true });
    execFileSync(makeAppxExe, ['unpack', '/p', sourceTemplate, '/d', stagingDir, '/o'], { stdio: 'inherit' });
  } else if (fs.existsSync(electronZipPath)) {
    console.log('   Building fresh MSIX staging directory from cached Electron runtime...');
    const appDir = path.join(stagingDir, 'app');
    const assetsDir = path.join(stagingDir, 'assets');
    fs.rmSync(stagingDir, { recursive: true, force: true });
    fs.mkdirSync(appDir, { recursive: true });
    fs.mkdirSync(assetsDir, { recursive: true });
    execFileSync('powershell.exe', [
      '-NoProfile', '-Command',
      `Expand-Archive -Path '${electronZipPath}' -DestinationPath '${appDir}' -Force`
    ], { stdio: 'inherit' });
    const defaultAsar = path.join(appDir, 'resources', 'default_app.asar');
    if (fs.existsSync(defaultAsar)) fs.unlinkSync(defaultAsar);
    const electronExe = path.join(appDir, 'electron.exe');
    const brandedExe = path.join(appDir, 'سبح بخشوع.exe');
    if (fs.existsSync(electronExe)) fs.renameSync(electronExe, brandedExe);

    const appxAssetsSrc = path.join(desktopDir, 'build', 'appx');
    for (const f of fs.readdirSync(appxAssetsSrc)) {
      fs.copyFileSync(path.join(appxAssetsSrc, f), path.join(assetsDir, f));
    }

    const pkg = JSON.parse(fs.readFileSync(path.join(desktopDir, 'package.json'), 'utf8'));
    const appxCfg = pkg.build.appx;
    const ver4 = `${pkg.version}.0`;
    const manifestTemplate = `<?xml version="1.0" encoding="utf-8"?>
<Package
  xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
  xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
  xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities">
  <Identity Name="${appxCfg.identityName}"
    ProcessorArchitecture="x64"
    Publisher="${appxCfg.publisher}"
    Version="${ver4}" />
  <Properties>
    <DisplayName>${appxCfg.displayName}</DisplayName>
    <PublisherDisplayName>${appxCfg.publisherDisplayName}</PublisherDisplayName>
    <Description>${pkg.description}</Description>
    <Logo>assets\\StoreLogo.png</Logo>
  </Properties>
  <Resources>
    <Resource Language="ar" />
    <Resource Language="en-US" />
  </Resources>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="${appxCfg.minVersion}" MaxVersionTested="${appxCfg.maxVersionTested}" />
  </Dependencies>
  <Capabilities>
    <rescap:Capability Name="runFullTrust"/>
  </Capabilities>
  <Applications>
    <Application Id="${appxCfg.applicationId}" Executable="app\\سبح بخشوع.exe" EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements
        BackgroundColor="${appxCfg.backgroundColor}"
        DisplayName="${appxCfg.displayName}"
        Square150x150Logo="assets\\Square150x150Logo.png"
        Square44x44Logo="assets\\Square44x44Logo.png"
        Description="${pkg.description}">
        <uap:DefaultTile Wide310x150Logo="assets\\Wide310x150Logo.png" Square310x310Logo="assets\\Square310x310Logo.png" />
      </uap:VisualElements>
    </Application>
  </Applications>
</Package>
`;
    fs.writeFileSync(manifestPath, manifestTemplate, 'utf8');
  } else {
    throw new Error('MSIX staging directory, template MSIX, and cached Electron zip are all missing.');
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

console.log('2. Updating AppxManifest.xml to Version 1.10.0.0...');
let manifestXml = fs.readFileSync(manifestPath, 'utf8');
manifestXml = manifestXml.replace(/Version="[0-9.]+"/, 'Version="1.10.0.0"');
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

console.log('3. Running Microsoft MakeAppx Tool to build Sabbeh_BiKhushue_v1.10_MicrosoftStore.msix...');
execFileSync(makeAppxExe, ['pack', '/d', stagingDir, '/p', outMsixPath, '/o'], { stdio: 'inherit' });

console.log('4. Copying MSIX package to Desktop...');
fs.copyFileSync(outMsixPath, desktopCopyPath);

const stat = fs.statSync(outMsixPath);
console.log('SUCCESS! Built MSIX package:', outMsixPath, 'Size:', (stat.size / (1024 * 1024)).toFixed(2), 'MB');
