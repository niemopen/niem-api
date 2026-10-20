
const assert = require("assert");

/**
 * Register assertions for a JSON validation report.
 *
 * @param {Function} registerTest httpYac test registration function
 * @param {object} response httpYac response
 * @param {"passed"|"failed"} expectedResult expected aggregate result
 * @returns {void}
 */
function assertValidationReport(registerTest, response, expectedResult) {
  registerTest(`returns a ${expectedResult} validation report`, () => {
    assert.ok(Array.isArray(response.parsedBody.tests));
    assert.ok(response.parsedBody.tests.length > 0);

    if (expectedResult === "passed") {
      assert.equal(response.parsedBody.errors, 0);
    }
    else {
      assert.ok(response.parsedBody.errors > 0);
    }
  });
}

module.exports = { assertValidationReport };
