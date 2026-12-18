cmake_minimum_required(VERSION 3.22.1)
project(sovereign_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/llama.cpp")
set(ONNXRUNTIME_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/onnxruntime")

find_library(log-lib log)
find_library(android-lib android)

# 1. Sovereign Llama JNI (GGUF LLM)
add_library(sovereign_llama SHARED
    sovereign_llama_jni.cpp
)

if(EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    message(STATUS "Sovereign Shell: Building with llama.cpp from ${LLAMA_CPP_DIR}")

    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

    add_subdirectory("${LLAMA_CPP_DIR}" llama_cpp_build EXCLUDE_FROM_ALL)

    target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_HAS_LLAMA_CPP=1)
    target_include_directories(sovereign_llama PRIVATE
        "${LLAMA_CPP_DIR}/include"
        "${LLAMA_CPP_DIR}/ggml/include"
    )
    target_link_libraries(sovereign_llama PRIVATE
        llama
        ${log-lib}
        ${android-lib}
    )
else()
    message(STATUS "Sovereign Shell: llama.cpp source not found at ${LLAMA_CPP_DIR}; building JNI bridge in stub-ready mode")
    target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_HAS_LLAMA_CPP=0)
    target_link_libraries(sovereign_llama PRIVATE
        ${log-lib}
        ${android-lib}
    )
endif()

# 2. Sovereign Piper ONNX JNI (Offline Neural TTS)
add_library(sovereign_piper SHARED
    piper_jni.cpp
)

set(ORT_HEADER "${ONNXRUNTIME_DIR}/include/onnxruntime_cxx_api.h")
set(ORT_LIB "${ONNXRUNTIME_DIR}/jni/${ANDROID_ABI}/libonnxruntime.so")

if(EXISTS "${ORT_HEADER}" AND EXISTS "${ORT_LIB}")
    message(STATUS "Sovereign Shell: Linking Piper ONNX Runtime for ${ANDROID_ABI}")
    add_library(onnxruntime_prebuilt SHARED IMPORTED)
    set_target_properties(onnxruntime_prebuilt PROPERTIES
        IMPORTED_LOCATION "${ORT_LIB}"
    )
    target_compile_definitions(sovereign_piper PRIVATE SOVEREIGN_HAS_PIPER_ONNX=1)
    target_include_directories(sovereign_piper PRIVATE "${ONNXRUNTIME_DIR}/include")
    target_link_libraries(sovereign_piper PRIVATE
        onnxruntime_prebuilt
        ${log-lib}
        ${android-lib}
    )
else()
    message(STATUS "Sovereign Shell: ONNX Runtime headers/lib not found at ${ONNXRUNTIME_DIR}; building Piper JNI bridge in ready mode")
    target_compile_definitions(sovereign_piper PRIVATE SOVEREIGN_HAS_PIPER_ONNX=0)
    target_link_libraries(sovereign_piper PRIVATE
        ${log-lib}
        ${android-lib}
    )
endif()
