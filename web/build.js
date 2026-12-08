const fs = require('fs');
const path = require('path');

const rootDir = __dirname;
const srcDir = path.join(rootDir, 'src');
const distDir = path.join(rootDir, 'dist');

console.log('[build] Starting build for Harmonix official website...');

// Clean and recreate dist directory
if (fs.existsSync(distDir)) {
  fs.rmSync(distDir, { recursive: true, force: true });
}
fs.mkdirSync(distDir, { recursive: true });

function copyRecursive(src, dest) {
  const stats = fs.statSync(src);
  if (stats.isDirectory()) {
    fs.mkdirSync(dest, { recursive: true });
    fs.readdirSync(src).forEach(child => {
      copyRecursive(path.join(src, child), path.join(dest, child));
    });
  } else {
    fs.copyFileSync(src, dest);
  }
}

// 1. Copy assets to dist/assets
const assetsSrc = path.join(srcDir, 'assets');
const assetsDist = path.join(distDir, 'assets');
if (fs.existsSync(assetsSrc)) {
  copyRecursive(assetsSrc, assetsDist);
  console.log('[build] Copied assets directory to dist/assets');
}

// 2. Copy CSS files to dist/ and dist/css/
const cssSrc = path.join(srcDir, 'css');
const cssDist = path.join(distDir, 'css');
fs.mkdirSync(cssDist, { recursive: true });
if (fs.existsSync(cssSrc)) {
  fs.readdirSync(cssSrc).forEach(file => {
    if (file.endsWith('.css')) {
      fs.copyFileSync(path.join(cssSrc, file), path.join(distDir, file));
      fs.copyFileSync(path.join(cssSrc, file), path.join(cssDist, file));
    }
  });
  console.log('[build] Copied CSS files to dist/ and dist/css/');
}

// 3. Copy JS files to dist/ and dist/js/
const jsSrc = path.join(srcDir, 'js');
const jsDist = path.join(distDir, 'js');
fs.mkdirSync(jsDist, { recursive: true });
if (fs.existsSync(jsSrc)) {
  fs.readdirSync(jsSrc).forEach(file => {
    if (file.endsWith('.js')) {
      fs.copyFileSync(path.join(jsSrc, file), path.join(distDir, file));
      fs.copyFileSync(path.join(jsSrc, file), path.join(jsDist, file));
    }
  });
  console.log('[build] Copied JS files to dist/ and dist/js/');
}

// 4. Copy manifest and HTML files
const manifestSrc = path.join(srcDir, 'site.webmanifest');
if (fs.existsSync(manifestSrc)) {
  fs.copyFileSync(manifestSrc, path.join(distDir, 'site.webmanifest'));
}

const indexHtmlSrc = path.join(srcDir, 'index.html');
if (fs.existsSync(indexHtmlSrc)) {
  fs.copyFileSync(indexHtmlSrc, path.join(distDir, 'index.html'));
}

const docsHtmlSrc = path.join(srcDir, 'docs.html');
if (fs.existsSync(docsHtmlSrc)) {
  const docsHtml = fs.readFileSync(docsHtmlSrc, 'utf8');
  fs.writeFileSync(path.join(distDir, 'docs.html'), docsHtml);
  const docsDir = path.join(distDir, 'docs');
  fs.mkdirSync(docsDir, { recursive: true });
  fs.writeFileSync(
    path.join(docsDir, 'index.html'),
    docsHtml.replace('<head>', '<head>\n  <base href="../">')
  );
}
console.log('[build] Copied manifest and HTML files to dist/ and dist/docs/');

console.log('[build] Harmonix website build completed successfully!');
