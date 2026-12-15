#ifndef SIMDJSON_FFI_H
#define SIMDJSON_FFI_H

#include <stddef.h>
#include <stdint.h>

/* Version of this Java/native binding itself. */
#define SJ_FFI_VERSION "0.1.0"

#ifdef __cplusplus
extern "C" {
#endif

typedef struct sj_doc sj_doc;
typedef struct sj_val sj_val;

/* JSON value types, mirrored by org.simdjson.ffm.JsonValue.Type (ordinal order). */
enum sj_type {
    SJ_TYPE_NULL = 0,
    SJ_TYPE_BOOL = 1,
    SJ_TYPE_INT64 = 2,
    SJ_TYPE_UINT64 = 3,
    SJ_TYPE_DOUBLE = 4,
    SJ_TYPE_STRING = 5,
    SJ_TYPE_ARRAY = 6,
    SJ_TYPE_OBJECT = 7
};

/* Stable error codes, mirrored by org.simdjson.ffm.SimdJsonException.Error. */
enum sj_error {
    SJ_OK = 0,
    SJ_ERR_INVALID_JSON = 1,
    SJ_ERR_INCORRECT_TYPE = 2,
    SJ_ERR_NO_SUCH_FIELD = 3,
    SJ_ERR_INDEX_OUT_OF_BOUNDS = 4,
    SJ_ERR_OUT_OF_MEMORY = 5,
    SJ_ERR_UNKNOWN = 6
};

/* Version of this binding (SJ_FFI_VERSION). */
const char* sj_ffi_version(void);

/* Version string of the bundled upstream simdjson. */
const char* sj_version(void);

/* Number of zeroed padding bytes required after the JSON document. */
size_t sj_padding(void);

/*
 * Parse a JSON document.
 *
 * `buf` must stay readable up to `buf + capacity`, where
 * `capacity >= len + sj_padding()`. The padding bytes must be zeroed.
 * The returned doc owns the buffer for its lifetime (no copy is made).
 */
int sj_parse(const uint8_t* buf, size_t len, size_t capacity, sj_doc** out);

/* Free the document and every sj_val allocated from it. */
void sj_doc_free(sj_doc* doc);

/* Root value. The returned sj_val is owned by the document. */
int sj_doc_root(const sj_doc* doc, sj_val** out);

int sj_val_type(const sj_val* val, int* out);

/* Object field lookup. */
int sj_val_get(const sj_val* val, const char* key, size_t key_len, sj_val** out);

/* Array element access. */
int sj_val_at(const sj_val* val, size_t index, sj_val** out);

/* Array length or object field count. */
int sj_val_size(const sj_val* val, size_t* out);

/*
 * String value. `*ptr` points into the document tape and is valid only
 * while the owning document is alive. Not NUL-terminated.
 */
int sj_val_string(const sj_val* val, const char** ptr, size_t* len);

int sj_val_int64(const sj_val* val, int64_t* out);
int sj_val_double(const sj_val* val, double* out);
int sj_val_bool(const sj_val* val, uint8_t* out);

/* Human readable message for an sj_error code. Never NULL. */
const char* sj_error_message(int error);

#ifdef __cplusplus
}
#endif

#endif /* SIMDJSON_FFI_H */
