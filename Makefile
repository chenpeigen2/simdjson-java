UNAME_S := $(shell uname -s)
ifeq ($(UNAME_S),Darwin)
  LIB_SUFFIX := dylib
  SHARED_FLAG := -dynamiclib
else
  LIB_SUFFIX := so
  SHARED_FLAG := -shared
endif

SIMDJSON_DIR ?= vendor/simdjson
NATIVE_OUT := build/native
NATIVE_LIB := $(NATIVE_OUT)/libsimdjson_ffi.$(LIB_SUFFIX)
JUNIT_JAR ?= .tools/junit.jar
JAVAC ?= javac
JAVA ?= java

.PHONY: all native compile test bench clean fetch

all: native compile

native: $(NATIVE_LIB)

$(NATIVE_LIB): native/simdjson_ffi.cpp native/simdjson_ffi.h $(SIMDJSON_DIR)/singleheader/simdjson.cpp $(SIMDJSON_DIR)/singleheader/simdjson.h
	mkdir -p $(NATIVE_OUT)
	clang++ -O3 -std=c++17 -fPIC $(SHARED_FLAG) \
		-I$(SIMDJSON_DIR)/singleheader \
		native/simdjson_ffi.cpp $(SIMDJSON_DIR)/singleheader/simdjson.cpp \
		-o $(NATIVE_LIB)

compile:
	mkdir -p build/classes
	$(JAVAC) -d build/classes $$(find src/main/java -name '*.java')

test: native compile
	mkdir -p build/test-classes
	$(JAVAC) -cp $(JUNIT_JAR):build/classes -d build/test-classes $$(find src/test/java -name '*.java')
	$(JAVA) --enable-native-access=ALL-UNNAMED -jar $(JUNIT_JAR) execute \
		--class-path build/classes:build/test-classes \
		--scan-class-path --fail-if-no-tests

bench: native compile
	mkdir -p build/bench-classes
	$(JAVAC) -cp build/classes -d build/bench-classes $$(find src/bench/java -name '*.java')
	$(JAVA) --enable-native-access=ALL-UNNAMED -cp build/classes:build/bench-classes \
		org.simdjson.ffm.Benchmark $(if $(FILE),$(FILE),$(SIMDJSON_DIR)/jsonexamples/twitter.json) $(if $(N),$(N),2000)

fetch:
	./scripts/fetch-simdjson.sh
	mkdir -p .tools
	curl -sfL -o .tools/junit.jar \
		https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.11.4/junit-platform-console-standalone-1.11.4.jar

clean:
	rm -rf build
