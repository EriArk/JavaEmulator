# Offer packed game resources to guests that open them as ordinary read-only files.
get_target_property(vfs_dir epocio SOURCE_DIR)
file(READ "${vfs_dir}/src/vfs.cpp" vfs_original)
set(vfs_patched "${vfs_original}")
abyss_replace_once(vfs_patched "#include <vfs/vfs.h>" "#include <vfs/vfs.h>\n#include \"zda_resources.h\"")
abyss_replace_once(vfs_patched "        physical_file(const utf16_str" [=[        std::vector<unsigned char> packed_contents;
        physical_file(const utf16_str &name, const utf16_str &archive, int mode, std::vector<unsigned char> bytes)
            : file(nullptr), input_name(name), physical_path(archive), fmode(mode), closed(false),
              packed_contents(std::move(bytes)) {
            file = packed_contents.empty() ? tmpfile() : fmemopen(packed_contents.data(), packed_contents.size(), "rb");
        }

        physical_file(const utf16_str]=])
abyss_replace_once(vfs_patched "        bool exists(const std::u16string &path) override {\n            std::optional<std::u16string> real_path = get_real_physical_path(path);\n            return real_path ? common::exists(common::ucs2_to_utf8(*real_path)) : false;"
    [=[        std::optional<abyss::zda::entry> packed_resource(const std::u16string &path) {
            auto key = abyss::zda::resource_path(path);
            if (!key) return {};
            auto archive = get_real_physical_path(key->archive);
            return archive ? abyss::zda::lookup(common::ucs2_to_utf8(*archive), key->member) : std::nullopt;
        }

        bool exists(const std::u16string &path) override {
            auto real = get_real_physical_path(path);
            return real && (common::exists(common::ucs2_to_utf8(*real)) || packed_resource(path).has_value());]=])
abyss_replace_once(vfs_patched [=[            if (!common::exists(real_path_utf8)) {
                return std::nullopt;
            }

            entry_info info;]=] [=[            if (!common::exists(real_path_utf8)) {
                auto resource = packed_resource(path);
                if (!resource) return std::nullopt;
                entry_info info{};
                info.full_path = common::ucs2_to_utf8(path);
                info.name = eka2l1::filename(info.full_path);
                info.type = resource->directory ? io_component_type::dir : io_component_type::file;
                info.attribute = io_attrib_write_protected;
                info.size = resource->size;
                info.last_write = common::get_last_modifiy_since_ad(common::utf8_to_ucs2(resource->archive));
                return info;
            }

            entry_info info;]=])
abyss_replace_once(vfs_patched [=[            if (!(mode & WRITE_MODE) && (!common::exists(real_path_utf8) || common::is_file(real_path_utf8, common::FILE_DIRECTORY))) {
                return nullptr;
            }]=] [=[            if (!(mode & (WRITE_MODE | APPEND_MODE)) && !common::exists(real_path_utf8)) {
                auto resource = packed_resource(path);
                if (!resource || resource->directory) return nullptr;
                auto bytes = abyss::zda::contents(*resource);
                if (!bytes) return nullptr;
                auto view = std::make_unique<physical_file>(path, common::utf8_to_ucs2(resource->archive), mode, std::move(*bytes));
                return view->is_open() ? std::move(view) : nullptr;
            }
            if (!(mode & WRITE_MODE) && common::is_file(real_path_utf8, common::FILE_DIRECTORY)) return nullptr;]=])
target_include_directories(epocio PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
abyss_patch_source(epocio "src/vfs.cpp" "${vfs_original}" "${vfs_patched}")
