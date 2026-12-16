#include "simdjson_ffi.h"

#include <deque>
#include <new>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "simdjson.h"

struct sj_val;

/* Common ownership for values/strings/lists produced by a parser handle. */
struct sj_owner {
    std::vector<sj_val*> values;
    std::deque<std::string> strings;
    std::vector<std::vector<sj_val*>> lists;

    virtual ~sj_owner();
    sj_val* own(simdjson::dom::element element);
    const char* own_string(std::string value, size_t* len);
};

struct sj_val {
    simdjson::dom::element element;
    sj_owner* owner;
    // Lazily populated element cache for DOM arrays: simdjson's
    // dom::array::at(index) is O(index), which makes indexed iteration O(n^2).
    std::vector<simdjson::dom::element>* array_cache;

    sj_val(simdjson::dom::element element, sj_owner* owner)
        : element(element), owner(owner), array_cache(nullptr) {}
    ~sj_val() { delete array_cache; }

    sj_val(const sj_val&) = delete;
    sj_val& operator=(const sj_val&) = delete;
};

sj_owner::~sj_owner() {
    for (sj_val* val : values) {
        delete val;
    }
}

sj_val* sj_owner::own(simdjson::dom::element element) {
    auto* val = new (std::nothrow) sj_val(element, this);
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

const char* sj_owner::own_string(std::string value, size_t* len) {
    strings.push_back(std::move(value));
    const std::string& stored = strings.back();
    if (len) {
        *len = stored.size();
    }
    return stored.data();
}

struct sj_doc : sj_owner {
    simdjson::dom::parser parser;
    simdjson::dom::element root;
};

struct sj_stream : sj_owner {
    simdjson::dom::parser parser;
    std::optional<simdjson::dom::document_stream> stream;
    std::optional<simdjson::dom::document_stream::iterator> it;
    std::optional<simdjson::dom::document_stream::iterator> end;
    // document_stream reuses one parser/tape per document, so each yielded
    // document is snapshotted into its own sj_doc to keep values valid.
    std::vector<sj_doc*> docs;

    ~sj_stream() {
        for (sj_doc* doc : docs) {
            delete doc;
        }
    }
};

/* --------------------------------------------------------- On-Demand types --- */

struct sj_odoc;
struct sj_oval;
struct sj_oobj;
struct sj_oarr;
struct sj_oiter;

struct sj_oval {
    sj_odoc* owner;
    std::optional<simdjson::ondemand::value> value;
    bool is_document;
};

struct sj_oobj {
    sj_odoc* owner;
    std::optional<simdjson::ondemand::object> object;
};

struct sj_oarr {
    sj_odoc* owner;
    std::optional<simdjson::ondemand::array> array;
};

struct sj_oiter {
    sj_odoc* owner;
    bool is_object;
    bool done;
    bool started;
    std::optional<simdjson::ondemand::object_iterator> object_it;
    std::optional<simdjson::ondemand::object_iterator> object_end;
    std::optional<simdjson::ondemand::array_iterator> array_it;
    std::optional<simdjson::ondemand::array_iterator> array_end;
};

struct sj_odoc {
    simdjson::ondemand::parser parser;
    std::optional<simdjson::ondemand::document> document;
    std::optional<simdjson::padded_string> owned_buffer;
    std::vector<sj_oval*> values;
    std::vector<sj_oobj*> objects;
    std::vector<sj_oarr*> arrays;
    std::vector<sj_oiter*> iters;

    ~sj_odoc() {
        for (auto* v : values) delete v;
        for (auto* o : objects) delete o;
        for (auto* a : arrays) delete a;
        for (auto* i : iters) delete i;
    }

    sj_oval* make_oval(simdjson::ondemand::value value) {
        auto* oval = new (std::nothrow) sj_oval{this, std::move(value), false};
        if (!oval) return nullptr;
        values.push_back(oval);
        return oval;
    }

    sj_oval* make_document_oval() {
        auto* oval = new (std::nothrow) sj_oval{this, std::nullopt, true};
        if (!oval) return nullptr;
        values.push_back(oval);
        return oval;
    }

    sj_oobj* make_object(simdjson::ondemand::object object) {
        auto* oobj = new (std::nothrow) sj_oobj{this, std::move(object)};
        if (!oobj) return nullptr;
        objects.push_back(oobj);
        return oobj;
    }

    sj_oarr* make_array(simdjson::ondemand::array array) {
        auto* oarr = new (std::nothrow) sj_oarr{this, std::move(array)};
        if (!oarr) return nullptr;
        arrays.push_back(oarr);
        return oarr;
    }

    sj_oiter* make_iter(bool is_object) {
        auto* iter = new (std::nothrow) sj_oiter{this, is_object, false, false,
                std::nullopt, std::nullopt, std::nullopt, std::nullopt};
        if (!iter) return nullptr;
        iters.push_back(iter);
        return iter;
    }
};

namespace {

int map_error(simdjson::error_code error) {
    switch (error) {
        case simdjson::SUCCESS: return SJ_OK;
        case simdjson::CAPACITY: return SJ_ERR_CAPACITY;
        case simdjson::MEMALLOC: return SJ_ERR_MEMALLOC;
        case simdjson::TAPE_ERROR: return SJ_ERR_TAPE_ERROR;
        case simdjson::DEPTH_ERROR: return SJ_ERR_DEPTH_ERROR;
        case simdjson::STRING_ERROR: return SJ_ERR_STRING_ERROR;
        case simdjson::T_ATOM_ERROR: return SJ_ERR_T_ATOM_ERROR;
        case simdjson::F_ATOM_ERROR: return SJ_ERR_F_ATOM_ERROR;
        case simdjson::N_ATOM_ERROR: return SJ_ERR_N_ATOM_ERROR;
        case simdjson::NUMBER_ERROR: return SJ_ERR_NUMBER_ERROR;
        case simdjson::BIGINT_ERROR: return SJ_ERR_BIGINT_ERROR;
        case simdjson::UTF8_ERROR: return SJ_ERR_UTF8_ERROR;
        case simdjson::UNINITIALIZED: return SJ_ERR_UNINITIALIZED;
        case simdjson::EMPTY: return SJ_ERR_EMPTY;
        case simdjson::UNESCAPED_CHARS: return SJ_ERR_UNESCAPED_CHARS;
        case simdjson::UNCLOSED_STRING: return SJ_ERR_UNCLOSED_STRING;
        case simdjson::UNSUPPORTED_ARCHITECTURE: return SJ_ERR_UNSUPPORTED_ARCHITECTURE;
        case simdjson::INCORRECT_TYPE: return SJ_ERR_INCORRECT_TYPE;
        case simdjson::NUMBER_OUT_OF_RANGE: return SJ_ERR_NUMBER_OUT_OF_RANGE;
        case simdjson::INDEX_OUT_OF_BOUNDS: return SJ_ERR_INDEX_OUT_OF_BOUNDS;
        case simdjson::NO_SUCH_FIELD: return SJ_ERR_NO_SUCH_FIELD;
        case simdjson::IO_ERROR: return SJ_ERR_IO_ERROR;
        case simdjson::INVALID_JSON_POINTER: return SJ_ERR_INVALID_JSON_POINTER;
        case simdjson::INVALID_URI_FRAGMENT: return SJ_ERR_INVALID_URI_FRAGMENT;
        case simdjson::UNEXPECTED_ERROR: return SJ_ERR_UNEXPECTED_ERROR;
        case simdjson::PARSER_IN_USE: return SJ_ERR_PARSER_IN_USE;
        case simdjson::OUT_OF_ORDER_ITERATION: return SJ_ERR_OUT_OF_ORDER_ITERATION;
        case simdjson::INSUFFICIENT_PADDING: return SJ_ERR_INSUFFICIENT_PADDING;
        case simdjson::INCOMPLETE_ARRAY_OR_OBJECT: return SJ_ERR_INCOMPLETE_ARRAY_OR_OBJECT;
        case simdjson::SCALAR_DOCUMENT_AS_VALUE: return SJ_ERR_SCALAR_DOCUMENT_AS_VALUE;
        case simdjson::OUT_OF_BOUNDS: return SJ_ERR_OUT_OF_BOUNDS;
        case simdjson::TRAILING_CONTENT: return SJ_ERR_TRAILING_CONTENT;
        case simdjson::OUT_OF_CAPACITY: return SJ_ERR_OUT_OF_CAPACITY;
        case simdjson::UNKNOWN_FIELD: return SJ_ERR_UNKNOWN_FIELD;
        default: return SJ_ERR_UNKNOWN;
    }
}

int map_dom_type(simdjson::dom::element_type type) {
    switch (type) {
        case simdjson::dom::element_type::NULL_VALUE: return SJ_TYPE_NULL;
        case simdjson::dom::element_type::BOOL: return SJ_TYPE_BOOL;
        case simdjson::dom::element_type::INT64: return SJ_TYPE_INT64;
        case simdjson::dom::element_type::UINT64: return SJ_TYPE_UINT64;
        case simdjson::dom::element_type::DOUBLE: return SJ_TYPE_DOUBLE;
        case simdjson::dom::element_type::STRING: return SJ_TYPE_STRING;
        case simdjson::dom::element_type::ARRAY: return SJ_TYPE_ARRAY;
        case simdjson::dom::element_type::OBJECT: return SJ_TYPE_OBJECT;
        case simdjson::dom::element_type::BIGINT: return SJ_TYPE_BIGINT;
        default: return SJ_TYPE_NULL;
    }
}

int map_ondemand_type(simdjson::ondemand::json_type type) {
    switch (type) {
        case simdjson::ondemand::json_type::array: return SJ_TYPE_ARRAY;
        case simdjson::ondemand::json_type::object: return SJ_TYPE_OBJECT;
        case simdjson::ondemand::json_type::string: return SJ_TYPE_STRING;
        case simdjson::ondemand::json_type::boolean: return SJ_TYPE_BOOL;
        case simdjson::ondemand::json_type::null: return SJ_TYPE_NULL;
        default: return SJ_TYPE_NULL;
    }
}

int map_number_type(simdjson::ondemand::number_type type) {
    switch (type) {
        case simdjson::ondemand::number_type::signed_integer: return SJ_TYPE_INT64;
        case simdjson::ondemand::number_type::unsigned_integer: return SJ_TYPE_UINT64;
        case simdjson::ondemand::number_type::big_integer: return SJ_TYPE_BIGINT;
        default: return SJ_TYPE_DOUBLE;
    }
}

struct ImplementationCache {
    std::vector<const simdjson::implementation*> impls;
    std::vector<std::string> names;
    std::vector<std::string> descriptions;

    ImplementationCache() {
        for (const simdjson::implementation* impl : simdjson::get_available_implementations()) {
            impls.push_back(impl);
            names.push_back(impl->name());
            descriptions.push_back(impl->description());
        }
    }
};

const ImplementationCache& implementation_cache() {
    static const ImplementationCache cache;
    return cache;
}

} // namespace

extern "C" {

/* ---------------------------------------------------------------- meta --- */

const char* sj_ffi_version(void) {
    return SJ_FFI_VERSION;
}

const char* sj_version(void) {
    return SIMDJSON_VERSION;
}

size_t sj_padding(void) {
    return simdjson::SIMDJSON_PADDING;
}

const char* sj_error_message(int error) {
    switch (error) {
        case SJ_ERR_UNKNOWN:
        case SJ_ERR_CAPACITY: return "This parser can't support a document that big";
        case SJ_ERR_MEMALLOC: return "Error allocating memory";
        case SJ_ERR_TAPE_ERROR: return "Something went wrong, generic error";
        case SJ_ERR_DEPTH_ERROR: return "The document exceeds the depth limitation";
        case SJ_ERR_STRING_ERROR: return "Problem while parsing a string";
        case SJ_ERR_T_ATOM_ERROR: return "Problem while parsing an atom starting with 't'";
        case SJ_ERR_F_ATOM_ERROR: return "Problem while parsing an atom starting with 'f'";
        case SJ_ERR_N_ATOM_ERROR: return "Problem while parsing an atom starting with 'n'";
        case SJ_ERR_NUMBER_ERROR: return "Problem while parsing a number";
        case SJ_ERR_BIGINT_ERROR: return "The integer value exceeds 64 bits";
        case SJ_ERR_UTF8_ERROR: return "The input is not valid UTF-8";
        case SJ_ERR_UNINITIALIZED: return "Unknown error, or uninitialized document";
        case SJ_ERR_EMPTY: return "No structural element found";
        case SJ_ERR_UNESCAPED_CHARS: return "Found unescaped characters in a string";
        case SJ_ERR_UNCLOSED_STRING: return "Missing quote at the end of a string";
        case SJ_ERR_UNSUPPORTED_ARCHITECTURE: return "Unsupported architecture";
        case SJ_ERR_INCORRECT_TYPE: return "JSON element has a different type than expected";
        case SJ_ERR_NUMBER_OUT_OF_RANGE: return "JSON number does not fit in 64 bits";
        case SJ_ERR_INDEX_OUT_OF_BOUNDS: return "JSON array index is out of bounds";
        case SJ_ERR_NO_SUCH_FIELD: return "JSON field not found in object";
        case SJ_ERR_IO_ERROR: return "Error reading a file";
        case SJ_ERR_INVALID_JSON_POINTER: return "Invalid JSON pointer syntax";
        case SJ_ERR_INVALID_URI_FRAGMENT: return "Invalid URI fragment";
        case SJ_ERR_UNEXPECTED_ERROR: return "Unexpected internal error";
        case SJ_ERR_PARSER_IN_USE: return "Parser is already in use";
        case SJ_ERR_OUT_OF_ORDER_ITERATION: return "Tried to iterate an array or object out of order";
        case SJ_ERR_INSUFFICIENT_PADDING: return "JSON does not have enough padding";
        case SJ_ERR_INCOMPLETE_ARRAY_OR_OBJECT: return "The document ends early";
        case SJ_ERR_SCALAR_DOCUMENT_AS_VALUE: return "A scalar document is treated as a value";
        case SJ_ERR_OUT_OF_BOUNDS: return "Attempted to access location outside of document";
        case SJ_ERR_TRAILING_CONTENT: return "Unexpected trailing content in the JSON input";
        case SJ_ERR_OUT_OF_CAPACITY: return "The capacity was exceeded";
        case SJ_ERR_UNKNOWN_FIELD: return "JSON field does not map to any member of the target";
        case SJ_OK: return "Success";
        default: return "Unknown error";
    }
}

uint8_t sj_error_is_fatal(int error) {
    return (error == SJ_ERR_TAPE_ERROR || error == SJ_ERR_INCOMPLETE_ARRAY_OR_OBJECT) ? 1 : 0;
}

/* ------------------------------------------------------ implementations --- */

size_t sj_implementation_count(void) {
    return implementation_cache().impls.size();
}

const char* sj_implementation_name(size_t index) {
    const auto& cache = implementation_cache();
    return index < cache.names.size() ? cache.names[index].c_str() : nullptr;
}

const char* sj_implementation_description(size_t index) {
    const auto& cache = implementation_cache();
    return index < cache.descriptions.size() ? cache.descriptions[index].c_str() : nullptr;
}

uint8_t sj_implementation_supported(size_t index) {
    const auto& cache = implementation_cache();
    return index < cache.impls.size() && cache.impls[index]->supported_by_runtime_system() ? 1 : 0;
}

const char* sj_active_implementation_name(void) {
    thread_local std::string active;
    active = simdjson::get_active_implementation()->name();
    return active.c_str();
}

int sj_set_implementation(const char* name, size_t name_len) {
    if (!name) {
        return SJ_ERR_UNKNOWN;
    }
    std::string_view requested(name, name_len);
    const simdjson::implementation* impl = nullptr;
    if (requested == "detect") {
        impl = simdjson::get_available_implementations().detect_best_supported();
    } else {
        impl = simdjson::get_available_implementations()[requested];
    }
    if (!impl) {
        return SJ_ERR_UNKNOWN;
    }
    if (!impl->supported_by_runtime_system()) {
        return SJ_ERR_UNSUPPORTED_ARCHITECTURE;
    }
    simdjson::get_active_implementation() = impl;
    return SJ_OK;
}

/* ------------------------------------------------------------- utilities --- */

uint8_t sj_validate_utf8(const uint8_t* buf, size_t len) {
    return simdjson::validate_utf8(reinterpret_cast<const char*>(buf), len) ? 1 : 0;
}

int sj_minify(const uint8_t* buf, size_t len, uint8_t* dst, size_t dst_capacity, size_t* out_len) {
    if (!dst || !out_len) {
        return SJ_ERR_UNKNOWN;
    }
    size_t dst_len = dst_capacity;
    simdjson::error_code error = simdjson::minify(
        reinterpret_cast<const char*>(buf), len, reinterpret_cast<char*>(dst), dst_len);
    if (error) {
        return map_error(error);
    }
    *out_len = dst_len;
    return SJ_OK;
}

/* -------------------------------------------------------------- DOM API --- */

int sj_parse(const uint8_t* buf, size_t len, size_t capacity, uint32_t flags, sj_doc** out) {
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    if (!buf && len != 0) {
        return SJ_ERR_TAPE_ERROR;
    }
    if (capacity < len) {
        return SJ_ERR_INSUFFICIENT_PADDING;
    }
    auto* doc = new (std::nothrow) sj_doc();
    if (!doc) {
        return SJ_ERR_MEMALLOC;
    }
    if (flags & SJ_PARSE_NUMBER_AS_STRING) {
        doc->parser.number_as_string(true);
    }
    simdjson::padded_string_view view(reinterpret_cast<const char*>(buf), len, capacity);
    auto result = doc->parser.parse(view);
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->root = result.value_unsafe();
    if (!doc->own(doc->root)) {
        delete doc;
        return SJ_ERR_MEMALLOC;
    }
    *out = doc;
    return SJ_OK;
}

int sj_parse_copy(const uint8_t* buf, size_t len, uint32_t flags, sj_doc** out) {
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    auto* doc = new (std::nothrow) sj_doc();
    if (!doc) {
        return SJ_ERR_MEMALLOC;
    }
    if (flags & SJ_PARSE_NUMBER_AS_STRING) {
        doc->parser.number_as_string(true);
    }
    auto result = doc->parser.parse(reinterpret_cast<const char*>(buf), len, true);
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->root = result.value_unsafe();
    if (!doc->own(doc->root)) {
        delete doc;
        return SJ_ERR_MEMALLOC;
    }
    *out = doc;
    return SJ_OK;
}

int sj_load(const char* path, size_t path_len, uint32_t flags, sj_doc** out) {
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    auto* doc = new (std::nothrow) sj_doc();
    if (!doc) {
        return SJ_ERR_MEMALLOC;
    }
    if (flags & SJ_PARSE_NUMBER_AS_STRING) {
        doc->parser.number_as_string(true);
    }
    auto result = doc->parser.load(std::string_view(path, path_len));
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->root = result.value_unsafe();
    if (!doc->own(doc->root)) {
        delete doc;
        return SJ_ERR_MEMALLOC;
    }
    *out = doc;
    return SJ_OK;
}

void sj_doc_free(sj_doc* doc) {
    delete doc;
}

int sj_doc_root(const sj_doc* doc, sj_val** out) {
    if (!doc || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = doc->values.empty() ? nullptr : doc->values.front();
    return *out ? SJ_OK : SJ_ERR_UNKNOWN;
}

int sj_doc_capacity(const sj_doc* doc, size_t* out) {
    if (!doc || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = doc->parser.capacity();
    return SJ_OK;
}

int sj_doc_max_depth(const sj_doc* doc, size_t* out) {
    if (!doc || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = doc->parser.max_depth();
    return SJ_OK;
}

int sj_parse_many(const uint8_t* buf, size_t len, size_t capacity, size_t batch_size, sj_stream** out) {
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    auto* stream = new (std::nothrow) sj_stream();
    if (!stream) {
        return SJ_ERR_MEMALLOC;
    }
    simdjson::padded_string_view view(reinterpret_cast<const char*>(buf), len, capacity);
    size_t window = batch_size == 0 ? simdjson::dom::DEFAULT_BATCH_SIZE : batch_size;
    auto result = stream->parser.parse_many(view, window);
    if (result.error()) {
        int error = map_error(result.error());
        delete stream;
        return error;
    }
    stream->stream.emplace(std::move(result).value_unsafe());
    stream->it.emplace(stream->stream->begin());
    stream->end.emplace(stream->stream->end());
    *out = stream;
    return SJ_OK;
}

int sj_stream_next(sj_stream* stream, sj_val** out, uint8_t* done) {
    if (!stream || !out || !done) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    *done = 0;
    if (!(*stream->it != *stream->end)) {
        *done = 1;
        return SJ_OK;
    }
    auto result = *(*stream->it);
    if (result.error()) {
        return map_error(result.error());
    }
    simdjson::dom::element element = result.value_unsafe();
    auto* copy = new (std::nothrow) sj_doc();
    if (!copy) {
        return SJ_ERR_MEMALLOC;
    }
    std::string raw = simdjson::to_string(element);
    auto reparsed = copy->parser.parse(raw);
    if (reparsed.error()) {
        int error = map_error(reparsed.error());
        delete copy;
        return error;
    }
    copy->root = reparsed.value_unsafe();
    if (!copy->own(copy->root)) {
        delete copy;
        return SJ_ERR_MEMALLOC;
    }
    stream->docs.push_back(copy);
    *out = copy->values.front();
    ++(*stream->it);
    return SJ_OK;
}

size_t sj_stream_truncated_bytes(const sj_stream* stream) {
    if (!stream || !stream->stream) {
        return 0;
    }
    return stream->stream->truncated_bytes();
}

void sj_stream_free(sj_stream* stream) {
    delete stream;
}

int sj_val_type(const sj_val* val, int* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = map_dom_type(val->element.type());
    return SJ_OK;
}

int sj_val_is_number(const sj_val* val, uint8_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = val->element.is_number() ? 1 : 0;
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
        return SJ_ERR_MEMALLOC;
    }
    *out = child;
    return SJ_OK;
}

int sj_val_at(const sj_val* val, size_t index, sj_val** out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    sj_val* mutable_val = const_cast<sj_val*>(val);
    if (mutable_val->element.type() != simdjson::dom::element_type::ARRAY) {
        return SJ_ERR_INCORRECT_TYPE;
    }
    if (!mutable_val->array_cache) {
        auto array_result = mutable_val->element.get_array();
        if (array_result.error()) {
            return map_error(array_result.error());
        }
        auto* cache = new (std::nothrow) std::vector<simdjson::dom::element>();
        if (!cache) {
            return SJ_ERR_MEMALLOC;
        }
        try {
            simdjson::dom::array array = array_result.value_unsafe();
            cache->reserve(array.size());
            for (auto element : array) {
                cache->push_back(element);
            }
        } catch (...) {
            delete cache;
            return SJ_ERR_MEMALLOC;
        }
        mutable_val->array_cache = cache;
    }
    if (index >= mutable_val->array_cache->size()) {
        return SJ_ERR_INDEX_OUT_OF_BOUNDS;
    }
    sj_val* child = val->owner->own((*mutable_val->array_cache)[index]);
    if (!child) {
        return SJ_ERR_MEMALLOC;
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

int sj_val_field_at(const sj_val* val, size_t index, const char** key, size_t* key_len, sj_val** out) {
    if (!val || !key || !key_len || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_object();
    if (result.error()) {
        return map_error(result.error());
    }
    simdjson::dom::object object = result.value_unsafe();
    size_t current = 0;
    for (auto field : object) {
        if (current == index) {
            *key = field.key.data();
            *key_len = field.key.size();
            sj_val* child = val->owner->own(field.value);
            if (!child) {
                return SJ_ERR_MEMALLOC;
            }
            *out = child;
            return SJ_OK;
        }
        ++current;
    }
    return SJ_ERR_INDEX_OUT_OF_BOUNDS;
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

int sj_val_uint64(const sj_val* val, uint64_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_uint64();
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

int sj_val_bigint(const sj_val* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.get_bigint();
    if (result.error()) {
        return map_error(result.error());
    }
    std::string_view view = result.value_unsafe();
    *ptr = view.data();
    *len = view.size();
    return SJ_OK;
}

int sj_val_at_pointer(const sj_val* val, const char* pointer, size_t len, sj_val** out) {
    if (!val || !pointer || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.at_pointer(std::string_view(pointer, len));
    if (result.error()) {
        return map_error(result.error());
    }
    sj_val* child = val->owner->own(result.value_unsafe());
    if (!child) {
        return SJ_ERR_MEMALLOC;
    }
    *out = child;
    return SJ_OK;
}

int sj_val_at_path(const sj_val* val, const char* path, size_t len, sj_val** out) {
    if (!val || !path || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.at_path(std::string_view(path, len));
    if (result.error()) {
        return map_error(result.error());
    }
    sj_val* child = val->owner->own(result.value_unsafe());
    if (!child) {
        return SJ_ERR_MEMALLOC;
    }
    *out = child;
    return SJ_OK;
}

int sj_val_at_path_wildcard(const sj_val* val, const char* path, size_t len, sj_val*** out, size_t* count) {
    if (!val || !path || !out || !count) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = val->element.at_path_with_wildcard(std::string_view(path, len));
    if (result.error()) {
        return map_error(result.error());
    }
    std::vector<simdjson::dom::element> elements = result.value_unsafe();
    std::vector<sj_val*> wrapped;
    for (simdjson::dom::element element : elements) {
        sj_val* child = val->owner->own(element);
        if (!child) {
            return SJ_ERR_MEMALLOC;
        }
        wrapped.push_back(child);
    }
    val->owner->lists.push_back(std::move(wrapped));
    *out = val->owner->lists.back().data();
    *count = val->owner->lists.back().size();
    return SJ_OK;
}

int sj_val_to_json(const sj_val* val, uint8_t pretty, int indent_step, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) {
        return SJ_ERR_UNKNOWN;
    }
    try {
        std::string json = pretty
            ? simdjson::prettify(val->element, indent_step > 0 ? indent_step : 4)
            : simdjson::to_string(val->element);
        *ptr = val->owner->own_string(std::move(json), len);
        return SJ_OK;
    } catch (...) {
        return SJ_ERR_UNKNOWN;
    }
}

/* --------------------------------------------------------- On-Demand API --- */

int sj_ondemand_parse(const uint8_t* buf, size_t len, size_t capacity, uint32_t flags, sj_odoc** out) {
    (void)flags;
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    auto* doc = new (std::nothrow) sj_odoc();
    if (!doc) {
        return SJ_ERR_MEMALLOC;
    }
    simdjson::padded_string_view view(reinterpret_cast<const char*>(buf), len, capacity);
    auto result = doc->parser.iterate(view);
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->document.emplace(std::move(result).value_unsafe());
    *out = doc;
    return SJ_OK;
}

int sj_ondemand_parse_copy(const uint8_t* buf, size_t len, uint32_t flags, sj_odoc** out) {
    (void)flags;
    if (!out) {
        return SJ_ERR_UNKNOWN;
    }
    *out = nullptr;
    auto* doc = new (std::nothrow) sj_odoc();
    if (!doc) {
        return SJ_ERR_MEMALLOC;
    }
    doc->owned_buffer.emplace(reinterpret_cast<const char*>(buf), len);
    const simdjson::padded_string& stored = *doc->owned_buffer;
    simdjson::padded_string_view view(stored.data(), stored.size(), stored.size() + simdjson::SIMDJSON_PADDING);
    auto result = doc->parser.iterate(view);
    if (result.error()) {
        int error = map_error(result.error());
        delete doc;
        return error;
    }
    doc->document.emplace(std::move(result).value_unsafe());
    *out = doc;
    return SJ_OK;
}

void sj_ondemand_free(sj_odoc* doc) {
    delete doc;
}

int sj_ondemand_root(sj_odoc* doc, sj_oval** out) {
    if (!doc || !doc->document || !out) {
        return SJ_ERR_UNKNOWN;
    }
    sj_oval* oval = doc->make_document_oval();
    if (!oval) {
        return SJ_ERR_MEMALLOC;
    }
    *out = oval;
    return SJ_OK;
}

int sj_ondemand_doc_value(sj_odoc* doc, sj_oval** out) {
    if (!doc || !doc->document || !out) {
        return SJ_ERR_UNKNOWN;
    }
    auto result = doc->document->get_value();
    if (result.error()) {
        return map_error(result.error());
    }
    sj_oval* oval = doc->make_oval(std::move(result).value_unsafe());
    if (!oval) {
        return SJ_ERR_MEMALLOC;
    }
    *out = oval;
    return SJ_OK;
}

int sj_oval_type(const sj_oval* val, int* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    sj_oval* mut = const_cast<sj_oval*>(val);
    if (mut->is_document) {
        auto result = mut->owner->document->type();
        if (result.error()) {
            return map_error(result.error());
        }
        simdjson::ondemand::json_type type = result.value_unsafe();
        if (type == simdjson::ondemand::json_type::number) {
            auto number_result = mut->owner->document->get_number_type();
            if (number_result.error()) {
                return map_error(number_result.error());
            }
            *out = map_number_type(number_result.value_unsafe());
        } else {
            *out = map_ondemand_type(type);
        }
        return SJ_OK;
    }
    auto result = mut->value->type();
    if (result.error()) {
        return map_error(result.error());
    }
    simdjson::ondemand::json_type type = result.value_unsafe();
    if (type == simdjson::ondemand::json_type::number) {
        auto number_result = mut->value->get_number_type();
        if (number_result.error()) {
            return map_error(number_result.error());
        }
        *out = map_number_type(number_result.value_unsafe());
    } else {
        *out = map_ondemand_type(type);
    }
    return SJ_OK;
}

int sj_oval_is_null(sj_oval* val, uint8_t* out) {
    if (!val || !out) {
        return SJ_ERR_UNKNOWN;
    }
    if (val->is_document) {
        auto result = val->owner->document->is_null();
        if (result.error()) {
            return map_error(result.error());
        }
        *out = result.value_unsafe() ? 1 : 0;
        return SJ_OK;
    }
    auto result = val->value->is_null();
    if (result.error()) {
        return map_error(result.error());
    }
    *out = result.value_unsafe() ? 1 : 0;
    return SJ_OK;
}

int sj_oval_string(sj_oval* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) {
        return SJ_ERR_UNKNOWN;
    }
    if (val->is_document) {
        auto result = val->owner->document->get_string(false);
        if (result.error()) return map_error(result.error());
        std::string_view view = result.value_unsafe();
        *ptr = view.data();
        *len = view.size();
        return SJ_OK;
    }
    auto result = val->value->get_string(false);
    if (result.error()) return map_error(result.error());
    std::string_view view = result.value_unsafe();
    *ptr = view.data();
    *len = view.size();
    return SJ_OK;
}

int sj_oval_int64(sj_oval* val, int64_t* out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_int64();
        if (result.error()) return map_error(result.error());
        *out = result.value_unsafe();
        return SJ_OK;
    }
    auto result = val->value->get_int64();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_oval_uint64(sj_oval* val, uint64_t* out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_uint64();
        if (result.error()) return map_error(result.error());
        *out = result.value_unsafe();
        return SJ_OK;
    }
    auto result = val->value->get_uint64();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_oval_double(sj_oval* val, double* out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_double();
        if (result.error()) return map_error(result.error());
        *out = result.value_unsafe();
        return SJ_OK;
    }
    auto result = val->value->get_double();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_oval_bool(sj_oval* val, uint8_t* out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_bool();
        if (result.error()) return map_error(result.error());
        *out = result.value_unsafe() ? 1 : 0;
        return SJ_OK;
    }
    auto result = val->value->get_bool();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe() ? 1 : 0;
    return SJ_OK;
}

int sj_oval_bigint(sj_oval* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) return SJ_ERR_UNKNOWN;
    int type = 0;
    int error = sj_oval_type(val, &type);
    if (error != SJ_OK) return error;
    if (type != SJ_TYPE_BIGINT && type != SJ_TYPE_UINT64 && type != SJ_TYPE_INT64) {
        return SJ_ERR_INCORRECT_TYPE;
    }
    return sj_oval_raw_json_token(val, ptr, len);
}

int sj_oval_raw_json(sj_oval* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->raw_json();
        if (result.error()) return map_error(result.error());
        std::string_view view = result.value_unsafe();
        *ptr = view.data();
        *len = view.size();
        return SJ_OK;
    }
    auto result = val->value->raw_json();
    if (result.error()) return map_error(result.error());
    std::string_view view = result.value_unsafe();
    *ptr = view.data();
    *len = view.size();
    return SJ_OK;
}

int sj_oval_raw_json_token(sj_oval* val, const char** ptr, size_t* len) {
    if (!val || !ptr || !len) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->raw_json_token();
        if (result.error()) return map_error(result.error());
        std::string_view view = result.value_unsafe();
        *ptr = view.data();
        *len = view.size();
        return SJ_OK;
    }
    std::string_view view = val->value->raw_json_token();
    *ptr = view.data();
    *len = view.size();
    return SJ_OK;
}

int sj_oval_object(sj_oval* val, sj_oobj** out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_object();
        if (result.error()) return map_error(result.error());
        sj_oobj* object = val->owner->make_object(std::move(result).value_unsafe());
        if (!object) return SJ_ERR_MEMALLOC;
        *out = object;
        return SJ_OK;
    }
    auto result = val->value->get_object();
    if (result.error()) return map_error(result.error());
    sj_oobj* object = val->owner->make_object(std::move(result).value_unsafe());
    if (!object) return SJ_ERR_MEMALLOC;
    *out = object;
    return SJ_OK;
}

int sj_oval_array(sj_oval* val, sj_oarr** out) {
    if (!val || !out) return SJ_ERR_UNKNOWN;
    if (val->is_document) {
        auto result = val->owner->document->get_array();
        if (result.error()) return map_error(result.error());
        sj_oarr* array = val->owner->make_array(std::move(result).value_unsafe());
        if (!array) return SJ_ERR_MEMALLOC;
        *out = array;
        return SJ_OK;
    }
    auto result = val->value->get_array();
    if (result.error()) return map_error(result.error());
    sj_oarr* array = val->owner->make_array(std::move(result).value_unsafe());
    if (!array) return SJ_ERR_MEMALLOC;
    *out = array;
    return SJ_OK;
}

int sj_oval_at_pointer(sj_oval* val, const char* pointer, size_t len, sj_oval** out) {
    if (!val || !pointer || !out) return SJ_ERR_UNKNOWN;
    std::string_view pointer_view(pointer, len);
    if (val->is_document) {
        auto result = val->owner->document->at_pointer(pointer_view);
        if (result.error()) return map_error(result.error());
        sj_oval* oval = val->owner->make_oval(std::move(result).value_unsafe());
        if (!oval) return SJ_ERR_MEMALLOC;
        *out = oval;
        return SJ_OK;
    }
    auto result = val->value->at_pointer(pointer_view);
    if (result.error()) return map_error(result.error());
    sj_oval* oval = val->owner->make_oval(std::move(result).value_unsafe());
    if (!oval) return SJ_ERR_MEMALLOC;
    *out = oval;
    return SJ_OK;
}

int sj_oobj_find_field(sj_oobj* obj, const char* key, size_t len, sj_oval** out) {
    if (!obj || !obj->object || !key || !out) return SJ_ERR_UNKNOWN;
    auto result = obj->object->find_field(std::string_view(key, len));
    if (result.error()) return map_error(result.error());
    sj_oval* oval = obj->owner->make_oval(std::move(result).value_unsafe());
    if (!oval) return SJ_ERR_MEMALLOC;
    *out = oval;
    return SJ_OK;
}

int sj_oobj_find_field_unordered(sj_oobj* obj, const char* key, size_t len, sj_oval** out) {
    if (!obj || !obj->object || !key || !out) return SJ_ERR_UNKNOWN;
    auto result = obj->object->find_field_unordered(std::string_view(key, len));
    if (result.error()) return map_error(result.error());
    sj_oval* oval = obj->owner->make_oval(std::move(result).value_unsafe());
    if (!oval) return SJ_ERR_MEMALLOC;
    *out = oval;
    return SJ_OK;
}

int sj_oobj_size(sj_oobj* obj, size_t* out) {
    if (!obj || !obj->object || !out) return SJ_ERR_UNKNOWN;
    auto result = obj->object->count_fields();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_oobj_begin(sj_oobj* obj, sj_oiter** out) {
    if (!obj || !obj->object || !out) return SJ_ERR_UNKNOWN;
    auto begin_result = obj->object->begin();
    if (begin_result.error()) return map_error(begin_result.error());
    auto end_result = obj->object->end();
    if (end_result.error()) return map_error(end_result.error());
    sj_oiter* iter = obj->owner->make_iter(true);
    if (!iter) return SJ_ERR_MEMALLOC;
    iter->object_it.emplace(std::move(begin_result.value_unsafe()));
    iter->object_end.emplace(std::move(end_result.value_unsafe()));
    *out = iter;
    return SJ_OK;
}

int sj_oarr_size(sj_oarr* arr, size_t* out) {
    if (!arr || !arr->array || !out) return SJ_ERR_UNKNOWN;
    auto result = arr->array->count_elements();
    if (result.error()) return map_error(result.error());
    *out = result.value_unsafe();
    return SJ_OK;
}

int sj_oarr_at(sj_oarr* arr, size_t index, sj_oval** out) {
    if (!arr || !arr->array || !out) return SJ_ERR_UNKNOWN;
    auto result = arr->array->at(index);
    if (result.error()) return map_error(result.error());
    sj_oval* oval = arr->owner->make_oval(std::move(result).value_unsafe());
    if (!oval) return SJ_ERR_MEMALLOC;
    *out = oval;
    return SJ_OK;
}

int sj_oarr_begin(sj_oarr* arr, sj_oiter** out) {
    if (!arr || !arr->array || !out) return SJ_ERR_UNKNOWN;
    auto begin_result = arr->array->begin();
    if (begin_result.error()) return map_error(begin_result.error());
    auto end_result = arr->array->end();
    if (end_result.error()) return map_error(end_result.error());
    sj_oiter* iter = arr->owner->make_iter(false);
    if (!iter) return SJ_ERR_MEMALLOC;
    iter->array_it.emplace(std::move(begin_result.value_unsafe()));
    iter->array_end.emplace(std::move(end_result.value_unsafe()));
    *out = iter;
    return SJ_OK;
}

int sj_oiter_next(sj_oiter* iter, const char** key, size_t* key_len, sj_oval** out, uint8_t* done) {
    if (!iter || !out || !done) return SJ_ERR_UNKNOWN;
    *out = nullptr;
    *done = 0;
    if (key) *key = nullptr;
    if (key_len) *key_len = 0;
    if (iter->done) {
        *done = 1;
        return SJ_OK;
    }
    if (iter->is_object) {
        if (!iter->started) {
            iter->started = true;
        } else {
            ++(*iter->object_it);
        }
        if (!(*iter->object_it != *iter->object_end)) {
            iter->done = true;
            *done = 1;
            return SJ_OK;
        }
        auto field_result = *(*iter->object_it);
        if (field_result.error()) return map_error(field_result.error());
        simdjson::ondemand::field field = std::move(field_result.value_unsafe());
        auto key_result = field.unescaped_key();
        if (key_result.error()) return map_error(key_result.error());
        std::string_view key_view = key_result.value_unsafe();
        if (key) *key = key_view.data();
        if (key_len) *key_len = key_view.size();
        sj_oval* oval = iter->owner->make_oval(std::move(field.value()));
        if (!oval) return SJ_ERR_MEMALLOC;
        *out = oval;
        return SJ_OK;
    }
    if (!iter->started) {
        iter->started = true;
    } else {
        ++(*iter->array_it);
    }
    if (!(*iter->array_it != *iter->array_end)) {
        iter->done = true;
        *done = 1;
        return SJ_OK;
    }
    auto value_result = *(*iter->array_it);
    if (value_result.error()) return map_error(value_result.error());
    sj_oval* oval = iter->owner->make_oval(std::move(value_result.value_unsafe()));
    if (!oval) return SJ_ERR_MEMALLOC;
    *out = oval;
    return SJ_OK;
}

} // extern "C"
