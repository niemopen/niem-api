
const { spawnSync } = require("child_process");
const fs = require("fs");
const path = require("path");

const repositoryRoot = path.resolve(__dirname, "../../../../../");
const httpyacEntry = path.resolve(
  path.dirname(require.resolve("httpyac")),
  "..",
  "bin",
  "httpyac.js"
);
const requestFile = path.resolve(__dirname, "../smoke/validation-cmf-media-types.http");
const reportFileArgument = "--report-file";
const httpyacArguments = [...process.argv.slice(2)];
const reportFileIndex = httpyacArguments.indexOf(reportFileArgument);
let reportFile;

if (reportFileIndex >= 0) {
  reportFile = httpyacArguments[reportFileIndex + 1];
  httpyacArguments.splice(reportFileIndex, 2);
}

function escapeXml(value) {
  return String(value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function createTestCase(name, status, message, duration) {
  const attributes = `name="${escapeXml(name)}" classname="CMF validation response formats" time="${duration}"`;

  if (status === "passed") {
    return `    <testcase ${attributes}/>`;
  }

  return `    <testcase ${attributes}>\n      <failure message="${escapeXml(message)}">${escapeXml(message)}</failure>\n    </testcase>`;
}

function validateCsvResponse(response) {
  const contentType = String(response.headers?.["content-type"] || "");
  const contentDisposition = String(response.headers?.["content-disposition"] || "");
  const body = String(response.body || "");
  const checks = [
    ["status == 200", response.statusCode === 200, `status was ${response.statusCode}`],
    ["content-type includes text/csv", contentType.includes("text/csv"), `content-type was ${contentType}`],
    ["content-disposition includes .csv", contentDisposition.includes(".csv"), `content-disposition was ${contentDisposition}`],
    ["header is present", body.includes("testId,status,entity"), "CSV header was not present"]
  ];

  return checks.map(([name, passed, message]) => ({
    name,
    passed,
    message: passed ? "" : message
  }));
}

function runHttpYac(args) {
  return spawnSync(process.execPath, [httpyacEntry, ...args], {
    cwd: repositoryRoot,
    encoding: "utf8",
    maxBuffer: 10 * 1024 * 1024
  });
}

const result = runHttpYac([
  "send",
  requestFile,
  "--all",
  "--json",
  "--output",
  "response",
  ...httpyacArguments
]);
let report;
const testCases = [];

try {
  report = JSON.parse(result.stdout);

  for (const request of report.requests || []) {
    if (request.response?.headers?.["content-type"]?.includes("text/csv")) {
      for (const check of validateCsvResponse(request.response)) {
        testCases.push(createTestCase(
          `CSV ${check.name}`,
          check.passed ? "passed" : "failed",
          check.message,
          request.duration || 0
        ));
      }
    }

    for (const test of request.testResults || []) {
      testCases.push(createTestCase(
        test.message,
        test.status === "SUCCESS" ? "passed" : "failed",
        test.message,
        request.duration || 0
      ));
    }
  }
}
catch (error) {
  testCases.push(createTestCase(
    "httpYac execution",
    "failed",
    `Could not parse httpYac JSON output: ${error.message}`,
    0
  ));
}

const failures = testCases.filter(test => test.includes("<failure ")).length;
const xml = [
  "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
  `<testsuites name="httpYac validation formats" tests="${testCases.length}" errors="0" failures="${failures}">`,
  `  <testsuite name="CMF validation response formats" tests="${testCases.length}" errors="0" failures="${failures}" skipped="0">`,
  ...testCases,
  "  </testsuite>",
  "</testsuites>",
  ""
].join("\n");

if (reportFile) {
  const outputPath = path.resolve(repositoryRoot, reportFile);
  fs.mkdirSync(path.dirname(outputPath), { recursive: true });
  fs.writeFileSync(outputPath, xml, "utf8");
}
else {
  process.stdout.write(xml);
}

if (result.status !== 0 || failures > 0) {
  process.exitCode = result.status || 1;
}
