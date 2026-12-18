package com.bnbiswas.fieldsalesapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shops")
data class ShopEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val assignedRepId: String,
    val active: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val unit: String,
    val pricePaisa: Long,
    val priceVersion: Int,
    val active: Boolean,
    val updatedAt: Long
)
