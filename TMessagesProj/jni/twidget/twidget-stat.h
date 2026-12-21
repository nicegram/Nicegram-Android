// region ng NCG-13617: widget metadata on older Android versions
#pragma once

#include <cstdint>
#include <linux/stat.h>
#include <sys/stat.h>
#include <sys/sysmacros.h>

namespace twidget {
inline struct statx basicStatx(const struct stat &st) {
    struct statx sx = {};
    sx.stx_mask = STATX_BASIC_STATS;
    sx.stx_blksize = static_cast<uint32_t>(st.st_blksize);
    sx.stx_nlink = static_cast<uint32_t>(st.st_nlink);
    sx.stx_uid = st.st_uid;
    sx.stx_gid = st.st_gid;
    sx.stx_mode = static_cast<uint16_t>(st.st_mode);
    sx.stx_ino = st.st_ino;
    sx.stx_size = static_cast<uint64_t>(st.st_size);
    sx.stx_blocks = static_cast<uint64_t>(st.st_blocks);
    sx.stx_atime = {st.st_atim.tv_sec, static_cast<uint32_t>(st.st_atim.tv_nsec), 0};
    sx.stx_mtime = {st.st_mtim.tv_sec, static_cast<uint32_t>(st.st_mtim.tv_nsec), 0};
    sx.stx_ctime = {st.st_ctim.tv_sec, static_cast<uint32_t>(st.st_ctim.tv_nsec), 0};
    sx.stx_dev_major = major(st.st_dev);
    sx.stx_dev_minor = minor(st.st_dev);
    sx.stx_rdev_major = major(st.st_rdev);
    sx.stx_rdev_minor = minor(st.st_rdev);
    return sx;
}
}
// endregion ng NCG-13617
