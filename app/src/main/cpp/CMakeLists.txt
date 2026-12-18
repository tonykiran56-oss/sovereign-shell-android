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

    # Compile llama.cpp & ggml with -O3 even in Android Debug builds (avoids 10-20x slowdown!)
    set(CMAKE_C_FLAGS_DEBUG "-O3 -DNDEBUG")
    set(CMAKE_CXX_FLAGS_DEBUG "-O3 -DNDEBUG")

    add_subdirectory("${LLAMA_CPP_DIR}" llama_cpp_build EXCLUDE_FROM_ALL)

    target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_HAS_LLAMA_CPP=1)
    target_compile_options(sovereign_llama PRIVATE -O3 -DNDEBUG)

    set(LLAMA_HEADER_FILE "${LLAMA_CPP_DIR}/include/llama.h")
    if(EXISTS "${LLAMA_HEADER_FILE}")
        file(READ "${LLAMA_HEADER_FILE}" LLAMA_HEADER_CONTENT)

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_model_get_vocab" _pos_vocab)
        if(_pos_vocab GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_VOCAB_API=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_VOCAB_API=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_model_load_from_file" _pos_model_load)
        if(_pos_model_load GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_MODEL_LOAD=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_MODEL_LOAD=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_model_free" _pos_model_free)
        if(_pos_model_free GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_MODEL_FREE=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_MODEL_FREE=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_init_from_model" _pos_init)
        if(_pos_init GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_INIT_API=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_NEW_INIT_API=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_memory_clear" _pos_mem_clear)
        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_kv_self_clear" _pos_kv_self)
        if(_pos_mem_clear GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_MEM_API=2)
        elseif(_pos_kv_self GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_MEM_API=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_MEM_API=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "struct llama_model_params" _pos_mp)
        if(_pos_mp GREATER -1)
            string(LENGTH "${LLAMA_HEADER_CONTENT}" _hdr_len_mp)
            math(EXPR _mp_slice_len "${_hdr_len_mp} - ${_pos_mp}")
            if(_mp_slice_len GREATER 1800)
                set(_mp_slice_len 1800)
            endif()
            string(SUBSTRING "${LLAMA_HEADER_CONTENT}" ${_pos_mp} ${_mp_slice_len} _mp_slice)
            string(FIND "${_mp_slice}" "bool use_mmap;" _pos_mmap)
            if(_pos_mmap GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MMAP=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MMAP=0)
            endif()
            string(FIND "${_mp_slice}" "bool use_direct_io;" _pos_direct_io)
            if(_pos_direct_io GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=0)
            endif()
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MMAP=0)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_sampler_init_penalties" _pos_pen)
        if(_pos_pen GREATER -1)
            string(LENGTH "${LLAMA_HEADER_CONTENT}" _hdr_len)
            math(EXPR _slice_len "${_hdr_len} - ${_pos_pen}")
            if(_slice_len GREATER 600)
                set(_slice_len 600)
            endif()
            string(SUBSTRING "${LLAMA_HEADER_CONTENT}" ${_pos_pen} ${_slice_len} _pen_slice)
            string(FIND "${_pen_slice}" "special_eos_id" _pos_pen9)
            string(FIND "${_pen_slice}" "n_vocab" _pos_pen5)
            if(_pos_pen9 GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_PENALTIES_API=9)
            elseif(_pos_pen5 GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_PENALTIES_API=5)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_PENALTIES_API=4)
            endif()
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_PENALTIES_API=4)
        endif()
    endif()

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

# 3. Sovereign Vosk STT JNI (Offline Speech Recognition)
set(VOSK_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/vosk")
add_library(sovereign_vosk SHARED
    vosk_jni.cpp
)

set(VOSK_HEADER "${VOSK_DIR}/include/vosk_api.h")
set(VOSK_LIB "${VOSK_DIR}/jni/${ANDROID_ABI}/libvosk.so")

if(EXISTS "${VOSK_HEADER}" AND EXISTS "${VOSK_LIB}")
    message(STATUS "Sovereign Shell: Linking Vosk STT for ${ANDROID_ABI}")
    add_library(vosk_prebuilt SHARED IMPORTED)
    set_target_properties(vosk_prebuilt PROPERTIES
        IMPORTED_LOCATION "${VOSK_LIB}"
    )
    target_compile_definitions(sovereign_vosk PRIVATE SOVEREIGN_HAS_VOSK=1)
    target_include_directories(sovereign_vosk PRIVATE "${VOSK_DIR}/include")
    target_link_libraries(sovereign_vosk PRIVATE
        vosk_prebuilt
        ${log-lib}
        ${android-lib}
    )
else()
    message(STATUS "Sovereign Shell: Vosk headers/lib not found at ${VOSK_DIR}; building Vosk JNI bridge in ready mode")
    target_compile_definitions(sovereign_vosk PRIVATE SOVEREIGN_HAS_VOSK=0)
    target_link_libraries(sovereign_vosk PRIVATE
        ${log-lib}
        ${android-lib}
    )
endif()
