#pragma once

#include "plugins/IAudioPlugin.h"

#include <memory>
#include <string>
#include <vector>

namespace pocketfl {

struct PluginMetaInfo {
    std::string id;
    std::string name;
    bool isInstrument;
};

class PluginRegistry {
public:
    static std::unique_ptr<IInstrumentPlugin> createInstrument(const std::string& pluginId);
    static std::unique_ptr<IEffectPlugin> createEffect(const std::string& pluginId);
    static std::vector<PluginMetaInfo> listAllPlugins();
};

} // namespace pocketfl
