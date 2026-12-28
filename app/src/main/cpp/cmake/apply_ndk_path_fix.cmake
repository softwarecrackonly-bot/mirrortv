# Normalize Windows paths returned by IPC::Cmd::can_run() / File::Which when
# OpenSSL's Configure detects the NDK clang and llvm-ar on a Windows build host.
# Without this, Cygwin Perl returns "/e/..." while ANDROID_NDK is "E:/..." and
# Configure wrongly falls back to looking for the removed NDK gcc wrapper.
# Provide the extra pure-Perl modules (Pod::Usage, ExtUtils::MakeMaker,
# Locale::Maketext::Simple, Params::Check) that minimal Git-for-Windows Perl
# lacks. `util/perl` is on Configure's @INC and `.` is on make recipes' @INC.
if(DEFINED PERL_MODULES_DIR AND EXISTS "${PERL_MODULES_DIR}")
    file(COPY "${PERL_MODULES_DIR}/" DESTINATION ".")
    file(COPY "${PERL_MODULES_DIR}/" DESTINATION "util/perl")
    message(STATUS "Copied bundled pure-Perl modules into OpenSSL source tree")
endif()

if(EXISTS "Configurations/15-android.conf")
    file(READ "Configurations/15-android.conf" _conf)
    if(NOT _conf MATCHES "ndk_cmp")
        set(_old [=[            # see if there is NDK clang on $PATH, "universal" or "standalone"
            if (which("clang") =~ m|^$ndk/.*/prebuilt/([^/]+)/|) {]=])
        set(_new [=[            # Normalize Windows paths returned by File::Which before NDK matching.
            my $ndk_cmp = $ndk;
            $ndk_cmp =~ s|\\|/|g;
            if ($^O =~ /^(cygwin|msys)$/ && $ndk_cmp =~ m|^([A-Za-z]):/(.*)$|) {
                $ndk_cmp = "/" . lc($1) . "/" . $2;
            }
            my $ndk_clang = which("clang") // "";
            $ndk_clang =~ s|\\|/|g;
            my $ndk_ar = which("llvm-ar") // "";
            $ndk_ar =~ s|\\|/|g;

            # see if there is NDK clang on $PATH, "universal" or "standalone"
            if ($ndk_clang =~ m|^$ndk_cmp/.*/prebuilt/([^/]+)/|i) {]=])
        string(FIND "${_conf}" "${_old}" _pos)
        if(NOT _pos EQUAL -1)
            string(REPLACE "${_old}" "${_new}" _conf "${_conf}")
        endif()
        set(_old_ar [=[                if (which("llvm-ar") =~ m|^$ndk/.*/prebuilt/([^/]+)/|) {]=])
        set(_new_ar [=[                if ($ndk_ar =~ m|^$ndk_cmp/.*/prebuilt/([^/]+)/|i) {]=])
        string(REPLACE "${_old_ar}" "${_new_ar}" _conf "${_conf}")
        file(WRITE "Configurations/15-android.conf" "${_conf}")
        message(STATUS "Applied Windows NDK clang path fix to OpenSSL Configure")
    endif()
endif()
