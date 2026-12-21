import {createPinia} from "pinia";
import {describe, expect, it} from "vitest";
import {RefereeWithRoleDEO, SetRefereeRoleDEO, UpdateRefereeDAO} from "@/types/referee_types";
import {useDashboardStore} from "@/utils/dashboard_store";

describe("CCC region", () => {
    it.each(["CCC", "REFEREE_AND_CCC"])("uses the current assignment for a %s session", role => {
        const store = useDashboardStore(createPinia());
        const user = {id: 3, firstName: "A", lastName: "Member", mail: "member@example.org", role};

        store.me = RefereeWithRoleDEO.parse(user);
        expect(store.cccRegionId).toBeNull();
        store.me = RefereeWithRoleDEO.parse({...user, cccRegionId: 7});
        expect(store.cccRegionId).toBe(7);
        store.me = RefereeWithRoleDEO.parse({...user, cccRegionId: null});
        expect(store.cccRegionId).toBeNull();
    });

    it("keeps the assignment in role changes and excludes it from self-service updates", () => {
        const user = {id: 3, role: "REFEREE_AND_CCC", cccRegionId: 7};
        expect(SetRefereeRoleDEO.parse(user)).toEqual(user);
        expect(UpdateRefereeDAO.parse(user)).not.toHaveProperty("cccRegionId");
    });
});
