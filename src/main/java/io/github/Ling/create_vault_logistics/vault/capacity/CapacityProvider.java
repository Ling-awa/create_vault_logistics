package io.github.Ling.create_vault_logistics.vault.capacity;

/** 由方块实体/站点暴露给检查站的容量来源。 */
public interface CapacityProvider {

    CapacitySnapshot capacitySnapshot();
}
