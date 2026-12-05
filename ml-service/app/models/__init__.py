from .als import ALSModel
from .content import ContentModel
from .hybrid import HybridModel
from .item_cf import ItemCFModel
from .popularity import PopularityModel, TrendingModel

MODEL_CLASSES = {
    "content": ContentModel,
    "item_cf": ItemCFModel,
    "als": ALSModel,
    "hybrid": HybridModel,
    "popularity": PopularityModel,
    "trending": TrendingModel,
}
TRAINABLE = ("content", "item_cf", "als", "hybrid", "popularity")
HEURISTIC = ("popularity", "trending")

__all__ = ["MODEL_CLASSES", "TRAINABLE", "HEURISTIC", "ContentModel", "ItemCFModel", "ALSModel", "HybridModel",
           "PopularityModel", "TrendingModel"]
