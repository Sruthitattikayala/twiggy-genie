const DISH_ID_REGEX = /\bD\d{4}\b/g
const RESTAURANT_ID_REGEX = /\bR\d{3}\b/g

export interface ExtractedCatalogIds {
  dishIds: string[]
  restaurantIds: string[]
}

/**
 * Extracts official Twiggy Genie catalog IDs (D0001-D3000, R001-R120) mentioned
 * in an assistant reply so the UI can hydrate live, orderable cards directly from
 * GET /api/dishes/{id} and GET /api/restaurants/{id}.
 */
export function extractCatalogIds(text: string): ExtractedCatalogIds {
  if (!text) return { dishIds: [], restaurantIds: [] }

  const dishMatches = text.match(DISH_ID_REGEX) ?? []
  const restMatches = text.match(RESTAURANT_ID_REGEX) ?? []

  return {
    dishIds: Array.from(new Set(dishMatches)).slice(0, 6),
    restaurantIds: Array.from(new Set(restMatches)).slice(0, 4),
  }
}
