
const assert = require("assert");
const zlib = require("zlib");

const CENTRAL_DIRECTORY_SIGNATURE = 0x02014b50;
const END_OF_CENTRAL_DIRECTORY_SIGNATURE = 0x06054b50;
const LOCAL_FILE_HEADER_SIGNATURE = 0x04034b50;

/**
 * Read ZIP entries without comparing archive metadata such as timestamps.
 *
 * @param {Buffer} archive ZIP archive bytes
 * @returns {Map<string, Buffer>} ZIP entry names and decompressed contents
 */
function readZipEntries(archive) {
  const minimumEndRecordOffset = Math.max(0, archive.length - 22 - 0xffff);
  let endRecordOffset = -1;

  for (let offset = archive.length - 22; offset >= minimumEndRecordOffset; offset--) {
    if (archive.readUInt32LE(offset) === END_OF_CENTRAL_DIRECTORY_SIGNATURE) {
      endRecordOffset = offset;
      break;
    }
  }

  assert.notEqual(endRecordOffset, -1, "ZIP end-of-central-directory record is missing");

  const entryCount = archive.readUInt16LE(endRecordOffset + 10);
  const centralDirectoryOffset = archive.readUInt32LE(endRecordOffset + 16);
  const entries = new Map();
  let offset = centralDirectoryOffset;

  for (let index = 0; index < entryCount; index++) {
    assert.equal(
      archive.readUInt32LE(offset),
      CENTRAL_DIRECTORY_SIGNATURE,
      `ZIP central-directory entry ${index} is invalid`
    );

    const compressionMethod = archive.readUInt16LE(offset + 10);
    const compressedSize = archive.readUInt32LE(offset + 20);
    const nameLength = archive.readUInt16LE(offset + 28);
    const extraLength = archive.readUInt16LE(offset + 30);
    const commentLength = archive.readUInt16LE(offset + 32);
    const localHeaderOffset = archive.readUInt32LE(offset + 42);
    const name = archive.subarray(offset + 46, offset + 46 + nameLength).toString("utf8");

    assert.equal(entries.has(name), false, `ZIP contains duplicate entry: ${name}`);
    assert.equal(
      archive.readUInt32LE(localHeaderOffset),
      LOCAL_FILE_HEADER_SIGNATURE,
      `ZIP local header is missing for: ${name}`
    );

    const localNameLength = archive.readUInt16LE(localHeaderOffset + 26);
    const localExtraLength = archive.readUInt16LE(localHeaderOffset + 28);
    const dataOffset = localHeaderOffset + 30 + localNameLength + localExtraLength;
    const compressedContents = archive.subarray(dataOffset, dataOffset + compressedSize);
    let contents;

    if (compressionMethod === 0) {
      contents = compressedContents;
    }
    else if (compressionMethod === 8) {
      contents = zlib.inflateRawSync(compressedContents);
    }
    else {
      throw new Error(`Unsupported ZIP compression method ${compressionMethod}: ${name}`);
    }

    entries.set(name, contents);
    offset += 46 + nameLength + extraLength + commentLength;
  }

  return entries;
}

/**
 * Compare ZIP entry names and decompressed contents while ignoring archive metadata.
 *
 * @param {Buffer} actualArchive Actual response archive
 * @param {Buffer} expectedArchive Committed golden archive
 * @returns {void}
 */
function assertZipContents(actualArchive, expectedArchive) {
  const actualEntries = readZipEntries(actualArchive);
  const expectedEntries = readZipEntries(expectedArchive);
  const actualNames = [...actualEntries.keys()].sort();
  const expectedNames = [...expectedEntries.keys()].sort();

  assert.deepStrictEqual(actualNames, expectedNames, "ZIP entry names differ");

  for (const name of expectedNames) {
    assert.deepStrictEqual(actualEntries.get(name), expectedEntries.get(name),
      `ZIP entry contents differ: ${name}`);
  }
}

module.exports = { assertZipContents };
