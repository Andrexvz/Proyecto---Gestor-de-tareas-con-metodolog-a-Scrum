import test from 'node:test';
import assert from 'node:assert/strict';
import { validateProjectFields, validateResolutionComment } from '../src/lib/functionalValidation';
test('Project requires the existing Spring code format and name bounds',()=>{
 for(const code of ['', 'A', 'a-b', 'A B', 'A'.repeat(21)]) assert.ok(validateProjectFields('Project',code));
 for(const code of ['AB','PROJ_123-X','A'.repeat(20)]) assert.equal(validateProjectFields('Project',code),null);
 assert.ok(validateProjectFields('ab','ABC'));assert.ok(validateProjectFields('x'.repeat(151),'ABC'));
});
test('Resolution comment is mandatory with the existing 3 to 500 character bounds',()=>{
 for(const text of ['', '   ', 'ab', 'x'.repeat(501)]) assert.ok(validateResolutionComment(text));
 for(const text of ['abc',' Resuelto ', 'x'.repeat(500)]) assert.equal(validateResolutionComment(text),null);
});