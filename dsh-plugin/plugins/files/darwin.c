#define _DARWIN_C_SOURCE
#include <node_api.h>
#include <sys/stat.h>
#include <sys/mount.h>
#include <sys/param.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

static napi_value error(napi_env env, int err) {
  const char *code = "EIO";
  switch (err) {
#define CODE(e) case e: code = #e; break
    CODE(ENOENT); CODE(ENOTDIR); CODE(ELOOP); CODE(EPERM); CODE(EACCES);
    CODE(EROFS); CODE(ENOTEMPTY); CODE(EBUSY); CODE(EEXIST); CODE(EXDEV);
    CODE(E2BIG); CODE(EINVAL); CODE(ENOTSUP); CODE(ENAMETOOLONG);
#undef CODE
  }
  napi_throw_error(env, code, strerror(err));
  return NULL;
}

static int fd(napi_env env, napi_value value) {
  int32_t out = -1;
  napi_get_value_int32(env, value, &out);
  return out;
}

static int name(napi_env env, napi_value value, char out[MAXPATHLEN]) {
  void *bytes;
  size_t length;
  if (napi_get_buffer_info(env, value, &bytes, &length) != napi_ok ||
      !length || length >= MAXPATHLEN || memchr(bytes, 0, length) || memchr(bytes, '/', length)) return 0;
  memcpy(out, bytes, length);
  out[length] = 0;
  return strcmp(out, ".") && strcmp(out, "..");
}

static void number(napi_env env, napi_value result, const char *key, double n) {
  napi_value value;
  napi_create_double(env, n, &value);
  napi_set_named_property(env, result, key, value);
}

static napi_value info(napi_env env, const struct stat *st) {
  napi_value result, value;
  char identity[64];
  snprintf(identity, sizeof identity, "%lld:%llu", (long long)st->st_dev, (unsigned long long)st->st_ino);
  napi_create_object(env, &result);
  napi_create_string_utf8(env, identity, NAPI_AUTO_LENGTH, &value);
  napi_set_named_property(env, result, "identity", value);
  const char *type = S_ISDIR(st->st_mode) ? "dir" : S_ISREG(st->st_mode) ? "file" : S_ISLNK(st->st_mode) ? "link" : "other";
  napi_create_string_utf8(env, type, NAPI_AUTO_LENGTH, &value);
  napi_set_named_property(env, result, "type", value);
  number(env, result, "size", st->st_size);
  number(env, result, "mtime", st->st_mtimespec.tv_sec * 1000.0 + st->st_mtimespec.tv_nsec / 1000000.0);
  return result;
}

static napi_value operate(napi_env env, napi_callback_info call) {
  napi_value args[4], result;
  size_t count = 4;
  void *data;
  napi_get_cb_info(env, call, &count, args, NULL, &data);
  const char op = *(const char *)data;
  int parent = count ? fd(env, args[0]) : -1, opened;
  char leaf[MAXPATHLEN], target[MAXPATHLEN];
  struct stat before, after;
  if (op == 'r') {
    opened = open("/", O_RDONLY | O_DIRECTORY | O_CLOEXEC);
  } else if (op == 'i') {
    if (fstat(parent, &before)) return error(env, errno);
    return info(env, &before);
  } else if (op == 'm') {
    struct statfs left, right;
    if (count < 2) return error(env, EINVAL);
    if (fstatfs(parent, &left) || fstatfs(fd(env, args[1]), &right)) return error(env, errno);
    napi_get_boolean(env, !memcmp(&left.f_fsid, &right.f_fsid, sizeof left.f_fsid), &result);
    return result;
  } else if (op == 'l' || op == 'h') {
    int copy = openat(parent, ".", O_RDONLY | O_DIRECTORY | O_CLOEXEC);
    if (copy < 0) return error(env, errno);
    DIR *dir = fdopendir(copy);
    if (!dir) { int err = errno; close(copy); return error(env, err); }
    napi_create_array(env, &result);
    struct dirent *entry;
    uint32_t index = 0;
    int err = 0;
    while (1) {
      errno = 0;
      entry = readdir(dir);
      if (!entry) { err = errno; break; }
      const char *n = entry->d_name;
      if (!strcmp(n, ".") || !strcmp(n, "..") || (op == 'h' && n[0] == '.')) continue;
      if (count > 1 && index >= 10000) { err = E2BIG; break; }
      napi_handle_scope scope;
      napi_value value;
      napi_open_handle_scope(env, &scope);
      napi_create_buffer_copy(env, entry->d_namlen, n, NULL, &value);
      napi_set_element(env, result, index++, value);
      napi_close_handle_scope(env, scope);
    }
    closedir(dir);
    return err ? error(env, err) : result;
  } else {
    if (count < 2 || !name(env, args[1], leaf)) return error(env, EINVAL);
    if (op == 'd') {
      opened = openat(parent, leaf, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
    } else if (op == 'f') {
      if (fstatat(parent, leaf, &before, AT_SYMLINK_NOFOLLOW)) return error(env, errno);
      if (!S_ISREG(before.st_mode)) return error(env, EACCES);
      opened = openat(parent, leaf, O_RDONLY | O_NONBLOCK | O_NOFOLLOW | O_CLOEXEC);
      if (opened >= 0) {
        int err = fstat(opened, &after) ? errno :
          (!S_ISREG(after.st_mode) || after.st_ino != before.st_ino || after.st_dev != before.st_dev) ? EACCES : 0;
        if (err) { close(opened); return error(env, err); }
      }
    } else if (op == 's') {
      if (fstatat(parent, leaf, &before, AT_SYMLINK_NOFOLLOW)) return error(env, errno);
      return info(env, &before);
    } else if (op == 'n' || op == 'u' || op == 'x') {
      int rc;
      if (op == 'n') {
        if (count < 4 || !name(env, args[3], target)) return error(env, EINVAL);
        rc = renameatx_np(parent, leaf, fd(env, args[2]), target, RENAME_EXCL);
      } else {
        rc = unlinkat(parent, leaf, op == 'x' ? AT_REMOVEDIR : 0);
      }
      if (rc) return error(env, errno);
      napi_get_undefined(env, &result);
      return result;
    } else return error(env, EINVAL);
  }
  if (opened < 0) return error(env, errno);
  napi_create_int32(env, opened, &result);
  return result;
}

NAPI_MODULE_INIT() {
  const char *const names[] = {"root", "dir", "file", "info", "stat", "sameMount", "list", "visible", "rename", "unlink", "rmdir"};
  static const char ops[] = "rdfismlhnux";
  for (size_t i = 0; i < sizeof ops - 1; i++) {
    napi_value fn;
    napi_create_function(env, names[i], NAPI_AUTO_LENGTH, operate, (void *)&ops[i], &fn);
    napi_set_named_property(env, exports, names[i], fn);
  }
  return exports;
}
