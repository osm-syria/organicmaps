#pragma once

#include "platform/products.hpp"

#include <map>
#include <optional>
#include <string>
#include <vector>

namespace downloader
{
// Dynamic configuration from MetaServer.
// Struct member variable names exactly match json fields.
struct MetaConfig
{
  using ServersList = std::vector<std::string>;
  ServersList servers;
  // Older meta servers do not advertise terrain mirrors: ParseMetaConfig takes the defaults.
  ServersList terrainServers;
  // Optional second set of mirrors for the maps and terrain blocks not listed in ownMaps / ownTerrain, e.g. a
  // regional server for some countries and the main mirrors for the rest. Empty: every file comes from servers.
  ServersList otherServers;
  ServersList otherTerrainServers;
  std::vector<std::string> ownMaps;
  std::vector<std::string> ownTerrain;
  using SettingsMap = std::map<std::string, std::string>;
  SettingsMap settings;
  std::optional<products::ProductsConfig> productsConfig;
};

std::optional<MetaConfig> ParseMetaConfig(std::string_view jsonStr);
}  // namespace downloader
