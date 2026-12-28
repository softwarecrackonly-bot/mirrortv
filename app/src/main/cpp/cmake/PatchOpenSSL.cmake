set(OPENSSL_PATCH_COMMAND PATCH_COMMAND
    ${CMAKE_COMMAND}
    -DTARGET=util/mkbuildinf.pl
    -P ${CMAKE_CURRENT_LIST_DIR}/scrub_mkbuildinf.cmake
    COMMAND ${CMAKE_COMMAND}
    -DPERL_MODULES_DIR=${CMAKE_CURRENT_LIST_DIR}/../perl-modules
    -P ${CMAKE_CURRENT_LIST_DIR}/apply_ndk_path_fix.cmake
)
