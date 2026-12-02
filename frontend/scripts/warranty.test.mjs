import test from 'node:test'
import assert from 'node:assert/strict'
import {
  MAX_WARRANTY_IMAGE_BYTES,
  MAX_WARRANTY_IMAGES,
  extractWarrantyError,
  validateWarrantyImageFile,
} from '../src/services/warranties.js'

test('validateWarrantyImageFile enforces size and supported mime types while permitting blank browser types', () => {
  assert.equal(MAX_WARRANTY_IMAGES, 5)
  assert.equal(validateWarrantyImageFile(null), 'Vui lòng chọn tệp ảnh hợp lệ.')
  assert.equal(validateWarrantyImageFile({ size: 0, type: 'image/png' }), 'Vui lòng chọn tệp ảnh hợp lệ.')
  assert.equal(
    validateWarrantyImageFile({ size: MAX_WARRANTY_IMAGE_BYTES + 1, type: 'image/png' }),
    'Kích thước ảnh minh họa tối đa 5 MB.'
  )
  assert.equal(
    validateWarrantyImageFile({ size: 1024, type: 'image/gif' }),
    'Chỉ hỗ trợ ảnh định dạng JPG, PNG hoặc WEBP.'
  )
  assert.equal(validateWarrantyImageFile({ size: 2048, type: 'image/jpeg' }), '')
  assert.equal(validateWarrantyImageFile({ size: 2048, type: 'image/webp' }), '')
  assert.equal(validateWarrantyImageFile({ size: 2048, type: '' }), '')
})

test('extractWarrantyError handles validation invalidParams, ProblemDetail, and error.message payloads', () => {
  assert.equal(
    extractWarrantyError({ response: { data: { detail: 'Kích thước ảnh minh họa tối đa 5 MB.' } } }),
    'Kích thước ảnh minh họa tối đa 5 MB.'
  )
  assert.equal(
    extractWarrantyError({ response: { data: { error: { message: 'File tải lên quá lớn.' } } } }),
    'File tải lên quá lớn.'
  )
  assert.equal(
    extractWarrantyError({
      response: {
        data: {
          detail: 'Dữ liệu đầu vào không hợp lệ',
          invalidParams: { issueDescription: 'Mô tả lỗi cần từ 10 đến 2000 ký tự.' },
        },
      },
    }),
    'Mô tả lỗi cần từ 10 đến 2000 ký tự.'
  )
})
