
const fs = require("fs");
const path = require("path");
const { spawnSync } = require("child_process");

const repositoryRoot = path.resolve(__dirname, "../../../../../");
const httpyacEntry = path.resolve(
  path.dirname(require.resolve("httpyac")),
  "..",
  "bin",
  "httpyac.js"
);
const [reportFile, ...httpyacArguments] = process.argv.slice(2);

if (!reportFile || httpyacArguments.length === 0) {
  process.stderr.write("Usage: run-httpyac-junit.cjs <report-file> <httpyac arguments...>\n");
  process.exitCode = 2;
}
else {
  const result = spawnSync(process.execPath, [httpyacEntry, ...httpyacArguments], {
    cwd: repositoryRoot,
    encoding: "utf8",
    maxBuffer: 20 * 1024 * 1024
  });
  const outputPath = path.resolve(repositoryRoot, reportFile);

  fs.mkdirSync(path.dirname(outputPath), { recursive: true });
  fs.writeFileSync(outputPath, result.stdout || "", "utf8");

  if (result.stderr) {
    process.stderr.write(result.stderr);
  }

  if (result.error) {
    process.stderr.write(`${result.error.message}\n`);
    process.exitCode = 1;
  }
  else if (result.status !== 0) {
    process.exitCode = result.status || 1;
  }
}
