#include "simdjson_ffi.h"

#include <new>
#include <string_view>
#include <vector>

#include "simdjson.h"

struct sj_doc;

struct sj_val {
    simdjson::dom::element element;
    sj_doc* owner;
};

struct sj_doc {
    simdjson::dom::parser parser;
    simdjson::dom::element root;
    std::vector<sj_val*> values;

    sj_val* own(simdjson::dom::element element) {
        auto* val = new (std::nothrow) sj_val{element, this};
        if (!val) {
            return nullptr;
        }
        try {
            values.push_back(val);
        } catch (...) {
            delete val;
            return nullptr;
        }
        return val;
    }
};

namespace {

int map_error(simdjson::error_code error) {
    switch (error) {
        case simdjson::SUCCESS:
            return SJ_OK;
        case simdjson::INCORRECT_TYPE:
            return SJ_ERR_INCORRECT_TYPE;
        case simdjson::NO_SUCH_FIELD:
            return SJ_ERR_NO_SUCH_FIELD;
        case simdjson::INDEX_OUT_OF_BOUNDS:
            return SJ_ERR_INDEX_OUT_OF_BOUNDS;
        case simdjson::MEMALLOC:
            return SJ_ERR_OUT_OF_MEMORY;
        default:
            return SJ_ERR_INVALID_JSON;
    }
}

int map_type(simdjson::dom::element_type type) {
    switch (type) {
        case simdjson::dom::element_type::NULL_VALUE:
            return SJ_TYPE_NULL;
        case simdjson::dom::element_type::BOOL:
            return SJ_TYPE_BOOL;
        case simdjson::dom::element_type::INT64:
            return SJ_TYPE_INT64;
        case simdjson::dom::element_type::UINT64:
            return SJ_TYPE_UINT64;
        case simdjson::dom::element_type::DOUBLE:
            return SJ_TYPE_DOUBLE;
        case simdjson::dom::element_type::STRING:
            return SJ_TYPE_STRING;
        case simdjson::dom::element_type::ARRAY:
            return SJ_TYPE_ARRAY;
        case simdjson::dom::element_type::OBJECT:
            return SJ_TYPE_OBJECT;
        default:
            return SJ_TYPE_NULL;
    }
}

} // namespace

extern "C" {

const char* sj_ffi_version(void) {
    return SJ_FFI_VERSION;
}

const char* sj_version(void) {
    return SIMDJSON_VERSION;
}

size_t sj_padding(void) {
    return simdjson::SIMDJSON_PADDING;
}

int sj_parse(const uint8_t* buf, size_t len, size_t capacity, sj_doc** out) {
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    if (!buf && len != 0) {
        return SJ_ERR_INVALID_JSON;
    }
    if (capacity < len) {
        return SJ_ERR_INVALID_JSON;
    }

    auto* doc = new (std::nothrow) sj_doc();
    if (!doc) {
        return SJ_ERR_OUT_OF_MEMORY;
    }

    // No copy: the caller guarantees padding past `len` up to `capacity`
    // (zero-filled) and keeps the buffer alive while the document lives.
    simdjson::padded_string_view view(
        reinterpret_cast<const char*>(buf), len, capacity);
    auto result = doc->parser.parse(view);
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->root = result.value_unsafe();
    if (!doc->own(doc->root)) {
        delete doc;
        return SJ_ERR_OUT_OF_MEMORY;
    }
    *out = doc;
    return SJ_OK;
}

void sj_doc_free(sj_doc* doc) {
    if (!doc) {
        return;
    }
    for (sj_val* val : doc->values) {
        delete val;
    }
    delete doc;
}

int sj_doc_root(const sj_doc* doc, sj_val** out) {
    if (!doc || !out) {
        return SJ_ERR_UNKNOWN;
    }
    // The root value is always the first value owned by the document.
    *out = doc->values.empty() ? nullptr : doc->values.front();
    return *out ? SJ_OK : SJ_ERR_UNKNOWN;
}

int sj_val_type(const sj_val* val, int* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = map_type(val->element.type());
    return SJ_OK;
}

int sj_val_get(const sj_val* val, const char* key, size_t key_len, sj_val** out) {
    if (!val || !key || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto object_result = val->element.get_object();
    if (object_result.error()) {
        return map_error(object_result.error());
    }
    auto field_result = object_result.value_unsafe()[std::string_view(key, key_len)];
    if (field_result.error()) {
        return map_error(field_result.error());
    }
    sj_val* child = val->owner->own(field_result.value_unsafe());
    if (!child) {
        return SJ_ERR_OUT_OF_MEMORY;
    }
    *out = child;
    return SJ_OK;
}

int sj_val_at(const sj_val* val, size_t index, sj_val** out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto array_result = val->element.get_array();
    if (array_result.error()) {
        return map_error(array_result.error());
    }
    auto element_result = array_result.value_unsafe().at(index);
    if (element_result.error()) {
        return map_error(element_result.error());
    }
    sj_val* child = val->owner->own(element_result.value_unsafe());
    if (!child) {
        return SJ_ERR_OUT_OF_MEMORY;
    }
    *out = child;
    return SJ_OK;
}

int sj_val_size(const sj_val* val, size_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    switch (val->element.type()) {
        case simdjson::dom::element_type::ARRAY: {
            auto result = val->element.get_array();
            if (result.error()) {
                return map_error(result.error());
            }
            *out = result.value_unsafe().size();
            return SJ_OK;
        }
        case simdjson::dom::element_type::OBJECT: {
            auto result = val->element.get_object();
            if (result.error()) {
                return map_error(result.error());
            }
            *out = result.value_unsafe().size();
            return SJ_OK;
        }
        default:
            return SJ_ERR_INCORRECT_TYPE;
    }
}

int sj_val_string(const sj_val* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_string();
    if (result.error()) {
        return map_error(result.error());
    }
    std::string_view view = result.value_unsafe();
    *ptr = view.data();
    *len = view.size();
    return SJ_OK;
}

int sj_val_int64(const sj_val* val, int64_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_int64();
    if (result.error()) {
        return map_error(result.error());
    }
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_val_double(const sj_val* val, double* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_double();
    if (result.error()) {
        return map_error(result.error());
    }
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_val_bool(const sj_val* val, uint8_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_bool();
    if (result.error()) {
        return map_error(result.error());
    }
    *out = result.value_unsafe() ? 1 : 0;
    return SJ_OK;
}

const char* sj_error_message(int error) {
    switch (error) {
        case SJ_OK:
            return "Success";
        case SJ_ERR_INVALID_JSON:
            return "Invalid JSON document";
        case SJ_ERR_INCORRECT_TYPE:
            return "JSON value has a different type than expected";
        case SJ_ERR_NO_SUCH_FIELD:
            return "JSON field does not exist in this object";
        case SJ_ERR_INDEX_OUT_OF_BOUNDS:
            return "JSON array index is out of bounds";
        case SJ_ERR_OUT_OF_MEMORY:
            return "Out of memory";
        default:
            return "Unknown error";
    }
}

} // extern "C"
