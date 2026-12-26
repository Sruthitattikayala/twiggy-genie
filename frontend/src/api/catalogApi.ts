import { apiClient } from './client'
import type { MenuItemDto, RestaurantDto } from '../types/api'

export interface RestaurantSearchParams {
  query?: string
  city?: string
  cuisine?: string
  minRating?: number
  maxPriceBand?: number
  openOnly?: boolean
  maxEtaMinutes?: number
  userLat?: number
  userLng?: number
  userCity?: string
}

export interface MenuFilterParams {
  diet?: string
  maxPrice?: number
  maxSpice?: number
  excludeAllergens?: string[]
  query?: string
  userLat?: number
  userLng?: number
  userCity?: string
}

export interface GlobalDishSearchParams extends MenuFilterParams {
  city?: string
  cuisine?: string
  openOnly?: boolean
  limit?: number
}

export const catalogApi = {
  async getCities(): Promise<string[]> {
    const { data } = await apiClient.get<string[]>('/api/restaurants/cities')
    return data
  },

  async getCuisines(): Promise<string[]> {
    const { data } = await apiClient.get<string[]>('/api/restaurants/cuisines')
    return data
  },

  async searchRestaurants(params: RestaurantSearchParams = {}): Promise<RestaurantDto[]> {
    const query: Record<string, string | number | boolean> = {}
    if (params.query?.trim()) query.query = params.query.trim()
    if (params.city?.trim()) query.city = params.city.trim()
    if (params.cuisine?.trim()) query.cuisine = params.cuisine.trim()
    if (params.minRating != null) query.minRating = params.minRating
    if (params.maxPriceBand != null) query.maxPriceBand = params.maxPriceBand
    if (params.openOnly != null) query.openOnly = params.openOnly
    if (params.maxEtaMinutes != null) query.maxEtaMinutes = params.maxEtaMinutes
    if (params.userLat != null) query.userLat = params.userLat
    if (params.userLng != null) query.userLng = params.userLng
    if (params.userCity?.trim()) query.userCity = params.userCity.trim()

    const { data } = await apiClient.get<RestaurantDto[]>('/api/restaurants/search', {
      params: query,
    })
    return data
  },

  async getRestaurant(
    restaurantId: string,
    opts?: { userLat?: number; userLng?: number; userCity?: string },
  ): Promise<RestaurantDto> {
    const { data } = await apiClient.get<RestaurantDto>(
      `/api/restaurants/${encodeURIComponent(restaurantId)}`,
      { params: opts },
    )
    return data
  },

  async getMenu(
    restaurantId: string,
    params: MenuFilterParams = {},
  ): Promise<MenuItemDto[]> {
    const query: Record<string, string | number> = {}
    if (params.diet?.trim()) query.diet = params.diet.trim()
    if (params.maxPrice != null) query.maxPrice = params.maxPrice
    if (params.maxSpice != null) query.maxSpice = params.maxSpice
    if (params.excludeAllergens && params.excludeAllergens.length > 0) {
      query.excludeAllergens = params.excludeAllergens.join(',')
    }
    if (params.query?.trim()) query.query = params.query.trim()
    if (params.userLat != null) query.userLat = params.userLat
    if (params.userLng != null) query.userLng = params.userLng
    if (params.userCity?.trim()) query.userCity = params.userCity.trim()

    const { data } = await apiClient.get<MenuItemDto[]>(
      `/api/restaurants/${encodeURIComponent(restaurantId)}/menu`,
      { params: query },
    )
    return data
  },

  async searchDishes(params: GlobalDishSearchParams = {}): Promise<MenuItemDto[]> {
    const query: Record<string, string | number | boolean> = {}
    if (params.query?.trim()) query.query = params.query.trim()
    if (params.city?.trim()) query.city = params.city.trim()
    if (params.cuisine?.trim()) query.cuisine = params.cuisine.trim()
    if (params.diet?.trim()) query.diet = params.diet.trim()
    if (params.maxPrice != null) query.maxPrice = params.maxPrice
    if (params.maxSpice != null) query.maxSpice = params.maxSpice
    if (params.excludeAllergens && params.excludeAllergens.length > 0) {
      query.excludeAllergens = params.excludeAllergens.join(',')
    }
    if (params.openOnly != null) query.openOnly = params.openOnly
    if (params.limit != null) query.limit = params.limit
    if (params.userLat != null) query.userLat = params.userLat
    if (params.userLng != null) query.userLng = params.userLng
    if (params.userCity?.trim()) query.userCity = params.userCity.trim()

    const { data } = await apiClient.get<MenuItemDto[]>('/api/dishes/search', {
      params: query,
    })
    return data
  },

  async getDish(
    dishId: string,
    opts?: { userLat?: number; userLng?: number; userCity?: string },
  ): Promise<MenuItemDto> {
    const { data } = await apiClient.get<MenuItemDto>(
      `/api/dishes/${encodeURIComponent(dishId)}`,
      { params: opts },
    )
    return data
  },
}
