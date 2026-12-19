#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// C-ABI foundation for future dynamic .so / CLAP-style mobile plugins on Android.
#define POCKETFL_PLUGIN_ABI_VERSION 1

typedef enum PocketFlPluginType {
    POCKETFL_PLUGIN_INSTRUMENT = 0,
    POCKETFL_PLUGIN_EFFECT = 1
} PocketFlPluginType;

typedef struct PocketFlParamDescriptor {
    int32_t id;
    const char* name;
    const char* unit;
    float min_value;
    float max_value;
    float default_value;
    int32_t is_stepped;
} PocketFlParamDescriptor;

typedef struct PocketFlPluginDescriptor {
    uint32_t abi_version;
    const char* id;
    const char* name;
    const char* vendor;
    PocketFlPluginType type;
    uint32_t param_count;
    const PocketFlParamDescriptor* params;
} PocketFlPluginDescriptor;

#ifdef __cplusplus
}
#endif
