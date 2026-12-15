#ifndef SIMDJSON_FFI_H
#define SIMDJSON_FFI_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* Version of this Java/native binding itself. */
#define SJ_FFI_VERSION "0.2.0"

typedef struct sj_doc sj_doc;
typedef struct sj_val sj_val;
typedef struct sj_stream sj_stream;
typedef struct sj_odoc sj_odoc;
typedef struct sj_oval sj_oval;
typedef struct sj_oobj sj_oobj;
typedef struct sj_oarr sj_oarr;
typedef struct sj_oiter sj_oiter;

/* JSON value types, mirrored by org.simdjson.ffm.JsonValueType. */
enum sj_type {
    SJ_TYPE_NULL = 0,
    SJ_TYPE_BOOL = 1,
    SJ_TYPE_INT64 = 2,
    SJ_TYPE_UINT64 = 3,
    SJ_TYPE_DOUBLE = 4,
    SJ_TYPE_STRING = 5,
    SJ_TYPE_ARRAY = 6,
    SJ_TYPE_OBJECT = 7,
    SJ_TYPE_BIGINT = 8
};

/* Stable error codes mirroring simdjson::error_code. */
enum sj_error {
    SJ_OK = 0,
    SJ_ERR_CAPACITY = 1,
    SJ_ERR_MEMALLOC = 2,
    SJ_ERR_TAPE_ERROR = 3,
    SJ_ERR_DEPTH_ERROR = 4,
    SJ_ERR_STRING_ERROR = 5,
    SJ_ERR_T_ATOM_ERROR = 6,
    SJ_ERR_F_ATOM_ERROR = 7,
    SJ_ERR_N_ATOM_ERROR = 8,
    SJ_ERR_NUMBER_ERROR = 9,
    SJ_ERR_BIGINT_ERROR = 10,
    SJ_ERR_UTF8_ERROR = 11,
    SJ_ERR_UNINITIALIZED = 12,
    SJ_ERR_EMPTY = 13,
    SJ_ERR_UNESCAPED_CHARS = 14,
    SJ_ERR_UNCLOSED_STRING = 15,
    SJ_ERR_UNSUPPORTED_ARCHITECTURE = 16,
    SJ_ERR_INCORRECT_TYPE = 17,
    SJ_ERR_NUMBER_OUT_OF_RANGE = 18,
    SJ_ERR_INDEX_OUT_OF_BOUNDS = 19,
    SJ_ERR_NO_SUCH_FIELD = 20,
    SJ_ERR_IO_ERROR = 21,
    SJ_ERR_INVALID_JSON_POINTER = 22,
    SJ_ERR_INVALID_URI_FRAGMENT = 23,
    SJ_ERR_UNEXPECTED_ERROR = 24,
    SJ_ERR_PARSER_IN_USE = 25,
    SJ_ERR_OUT_OF_ORDER_ITERATION = 26,
    SJ_ERR_INSUFFICIENT_PADDING = 27,
    SJ_ERR_INCOMPLETE_ARRAY_OR_OBJECT = 28,
    SJ_ERR_SCALAR_DOCUMENT_AS_VALUE = 29,
    SJ_ERR_OUT_OF_BOUNDS = 30,
    SJ_ERR_TRAILING_CONTENT = 31,
    SJ_ERR_OUT_OF_CAPACITY = 32,
    SJ_ERR_UNKNOWN_FIELD = 33,
    SJ_ERR_UNKNOWN = 99
};

/* Parse flags for sj_parse / sj_ondemand_parse. */
#define SJ_PARSE_NUMBER_AS_STRING 1u

/* ---------------------------------------------------------------- meta --- */

const char* sj_ffi_version(void);
const char* sj_version(void);
size_t sj_padding(void);
const char* sj_error_message(int error);
uint8_t sj_error_is_fatal(int error);

/* ------------------------------------------------------ implementations --- */

size_t sj_implementation_count(void);
const char* sj_implementation_name(size_t index);
const char* sj_implementation_description(size_t index);
uint8_t sj_implementation_supported(size_t index);
const char* sj_active_implementation_name(void);
/* Selects an implementation by name. Use "detect" for the best supported. */
int sj_set_implementation(const char* name, size_t name_len);

/* ------------------------------------------------------------- utilities --- */

uint8_t sj_validate_utf8(const uint8_t* buf, size_t len);
int sj_minify(const uint8_t* buf, size_t len, uint8_t* dst, size_t dst_capacity, size_t* out_len);

/* -------------------------------------------------------------- DOM API --- */

/* Parse a padded buffer without copying. `capacity >= len + sj_padding()`. */
int sj_parse(const uint8_t* buf, size_t len, size_t capacity, uint32_t flags, sj_doc** out);
/* Parse by copying the buffer into a padded string owned by the document. */
int sj_parse_copy(const uint8_t* buf, size_t len, uint32_t flags, sj_doc** out);
/* Load and parse a file (copies the file content). */
int sj_load(const char* path, size_t path_len, uint32_t flags, sj_doc** out);
void sj_doc_free(sj_doc* doc);
int sj_doc_root(const sj_doc* doc, sj_val** out);
int sj_doc_capacity(const sj_doc* doc, size_t* out);
int sj_doc_max_depth(const sj_doc* doc, size_t* out);

/* Stream of multiple documents (parse_many). */
int sj_parse_many(const uint8_t* buf, size_t len, size_t capacity, size_t batch_size, sj_stream** out);
/* Sets *out to the next document value and *done to 1 at end of stream. */
int sj_stream_next(sj_stream* stream, sj_val** out, uint8_t* done);
size_t sj_stream_truncated_bytes(const sj_stream* stream);
void sj_stream_free(sj_stream* stream);

int sj_val_type(const sj_val* val, int* out);
int sj_val_is_number(const sj_val* val, uint8_t* out);
int sj_val_get(const sj_val* val, const char* key, size_t key_len, sj_val** out);
int sj_val_at(const sj_val* val, size_t index, sj_val** out);
int sj_val_size(const sj_val* val, size_t* out);
int sj_val_field_at(const sj_val* val, size_t index, const char** key, size_t* key_len, sj_val** out);
int sj_val_string(const sj_val* val, const char** ptr, size_t* len);
int sj_val_int64(const sj_val* val, int64_t* out);
int sj_val_uint64(const sj_val* val, uint64_t* out);
int sj_val_double(const sj_val* val, double* out);
int sj_val_bool(const sj_val* val, uint8_t* out);
int sj_val_bigint(const sj_val* val, const char** ptr, size_t* len);
int sj_val_at_pointer(const sj_val* val, const char* pointer, size_t len, sj_val** out);
int sj_val_at_path(const sj_val* val, const char* path, size_t len, sj_val** out);
int sj_val_at_path_wildcard(const sj_val* val, const char* path, size_t len, sj_val*** out, size_t* count);
/* Compact (pretty=0) or pretty-printed (pretty!=0) JSON serialization. */
int sj_val_to_json(const sj_val* val, uint8_t pretty, int indent_step, const char** ptr, size_t* len);

/* --------------------------------------------------------- On-Demand API --- */

int sj_ondemand_parse(const uint8_t* buf, size_t len, size_t capacity, uint32_t flags, sj_odoc** out);
int sj_ondemand_parse_copy(const uint8_t* buf, size_t len, uint32_t flags, sj_odoc** out);
void sj_ondemand_free(sj_odoc* doc);
/* Root document value (only valid for object/array roots; scalars use the doc getters). */
int sj_ondemand_root(sj_odoc* doc, sj_oval** out);
int sj_ondemand_doc_value(sj_odoc* doc, sj_oval** out);

int sj_oval_type(const sj_oval* val, int* out);
int sj_oval_is_null(sj_oval* val, uint8_t* out);
int sj_oval_string(sj_oval* val, const char** ptr, size_t* len);
int sj_oval_int64(sj_oval* val, int64_t* out);
int sj_oval_uint64(sj_oval* val, uint64_t* out);
int sj_oval_double(sj_oval* val, double* out);
int sj_oval_bool(sj_oval* val, uint8_t* out);
int sj_oval_bigint(sj_oval* val, const char** ptr, size_t* len);
int sj_oval_raw_json(sj_oval* val, const char** ptr, size_t* len);
int sj_oval_raw_json_token(sj_oval* val, const char** ptr, size_t* len);
int sj_oval_object(sj_oval* val, sj_oobj** out);
int sj_oval_array(sj_oval* val, sj_oarr** out);
int sj_oval_at_pointer(sj_oval* val, const char* pointer, size_t len, sj_oval** out);

int sj_oobj_find_field(sj_oobj* obj, const char* key, size_t len, sj_oval** out);
int sj_oobj_find_field_unordered(sj_oobj* obj, const char* key, size_t len, sj_oval** out);
int sj_oobj_size(sj_oobj* obj, size_t* out);
int sj_oobj_begin(sj_oobj* obj, sj_oiter** out);

int sj_oarr_size(sj_oarr* arr, size_t* out);
int sj_oarr_at(sj_oarr* arr, size_t index, sj_oval** out);
int sj_oarr_begin(sj_oarr* arr, sj_oiter** out);

/* Iterates object fields (key != NULL) or array elements (key == NULL). */
int sj_oiter_next(sj_oiter* iter, const char** key, size_t* key_len, sj_oval** out, uint8_t* done);

#ifdef __cplusplus
}
#endif

#endif /* SIMDJSON_FFI_H */
