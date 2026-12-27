cmake_minimum_required(VERSION 3.22.1)
project(sovereign_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/llama.cpp")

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

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_memory_seq_rm" _pos_mem_seq_rm)
        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_kv_self_seq_rm" _pos_kv_self_seq_rm)
        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_kv_cache_seq_rm" _pos_kv_cache_seq_rm)
        if(_pos_mem_seq_rm GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM=0)
        endif()
        if(_pos_kv_self_seq_rm GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_KV_SELF_SEQ_RM=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_KV_SELF_SEQ_RM=0)
        endif()
        if(_pos_kv_cache_seq_rm GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_KV_CACHE_SEQ_RM=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_KV_CACHE_SEQ_RM=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "llama_set_n_threads" _pos_set_threads)
        if(_pos_set_threads GREATER -1)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_SET_N_THREADS=1)
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_SET_N_THREADS=0)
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
            string(FIND "${_mp_slice}" "bool use_mlock;" _pos_mlock)
            if(_pos_mlock GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MLOCK=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MLOCK=0)
            endif()
            string(FIND "${_mp_slice}" "bool use_direct_io;" _pos_direct_io)
            if(_pos_direct_io GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=0)
            endif()
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MMAP=0)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_MLOCK=0)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO=0)
        endif()

        string(FIND "${LLAMA_HEADER_CONTENT}" "struct llama_context_params" _pos_cp)
        if(_pos_cp GREATER -1)
            string(LENGTH "${LLAMA_HEADER_CONTENT}" _hdr_len_cp)
            math(EXPR _cp_slice_len "${_hdr_len_cp} - ${_pos_cp}")
            if(_cp_slice_len GREATER 3500)
                set(_cp_slice_len 3500)
            endif()
            string(SUBSTRING "${LLAMA_HEADER_CONTENT}" ${_pos_cp} ${_cp_slice_len} _cp_slice)
            string(FIND "${_cp_slice}" "type_k;" _pos_type_k)
            string(FIND "${_cp_slice}" "type_v;" _pos_type_v)
            if(_pos_type_k GREATER -1 AND _pos_type_v GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_TYPE_KV=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_TYPE_KV=0)
            endif()
            string(FIND "${_cp_slice}" "flash_attn_type;" _pos_fa_enum)
            string(FIND "${_cp_slice}" "bool flash_attn;" _pos_fa_bool)
            if(_pos_fa_enum GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_FLASH_ATTN_API=2)
            elseif(_pos_fa_bool GREATER -1)
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_FLASH_ATTN_API=1)
            else()
                target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_FLASH_ATTN_API=0)
            endif()
        else()
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_HAS_TYPE_KV=0)
            target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_LLAMA_FLASH_ATTN_API=0)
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

# 2. Sovereign Vosk STT JNI (Offline Speech Recognition)
set(VOSK_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/vosk")
add_library(sovereign_vosk SHARED
    vosk_jni.cpp
)

set(VOSK_HEADER "${VOSK_DIR}/include/vosk_api.h")
set(VOSK_LIB_JNILIBS "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libvosk.so")
set(VOSK_LIB_THIRD_PARTY "${VOSK_DIR}/jni/${ANDROID_ABI}/libvosk.so")

if(EXISTS "${VOSK_LIB_JNILIBS}")
    set(VOSK_LIB "${VOSK_LIB_JNILIBS}")
elseif(EXISTS "${VOSK_LIB_THIRD_PARTY}")
    set(VOSK_LIB "${VOSK_LIB_THIRD_PARTY}")
else()
    set(VOSK_LIB "")
endif()

if(EXISTS "${VOSK_HEADER}" AND NOT "${VOSK_LIB}" STREQUAL "")
    message(STATUS "Sovereign Shell: Linking sovereign_vosk with Vosk STT (${VOSK_LIB}) for ${ANDROID_ABI}")
    add_library(vosk_prebuilt SHARED IMPORTED)
    set_target_properties(vosk_prebuilt PROPERTIES
        IMPORTED_LOCATION "${VOSK_LIB}"
        IMPORTED_NO_SONAME TRUE
    )
    target_compile_definitions(sovereign_vosk PRIVATE SOVEREIGN_HAS_VOSK=1)
    target_include_directories(sovereign_vosk PRIVATE "${VOSK_DIR}/include")
    target_link_libraries(sovereign_vosk PRIVATE
        vosk_prebuilt
        ${log-lib}
        ${android-lib}
    )
else()
    message(STATUS "Sovereign Shell: Vosk header/lib not found (header=${VOSK_HEADER}, lib=${VOSK_LIB}); building sovereign_vosk in fallback mode")
    target_compile_definitions(sovereign_vosk PRIVATE SOVEREIGN_HAS_VOSK=0)
    target_link_libraries(sovereign_vosk PRIVATE
        ${log-lib}
        ${android-lib}
    )
endif()
