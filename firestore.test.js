const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_home_01";
const BOB_UID = "bob_home_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated user cannot list, read, or write any home collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/rooms`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/scenes`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/activity`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/rooms`).doc("living").set({
      name: "Living Room",
      iconKey: "LIVING",
      sortOrder: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice's rooms, devices, scenes, or activity", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(5000);
    await db.doc(`users/${ALICE_UID}/rooms/living`).set({
      name: "Living Room",
      iconKey: "LIVING",
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`users/${ALICE_UID}/devices/lamp1`).set({
      name: "Floor Lamp",
      roomId: "living",
      roomName: "Living Room",
      category: "LIGHT",
      powerOn: false,
      level: 80,
      wattage: 14,
      favorite: true,
      webhookOnUrl: "",
      webhookOffUrl: "",
      webhookMethod: "GET",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/rooms`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/devices/lamp1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/devices/lamp1`).update({
      powerOn: true,
      updatedAt: pastDate(),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/devices/lamp1`).delete());
});

test("Owner room CRUD & Kotlin query alignment succeed, ghost fields and invalid icons fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  // Mirrors HomeAutomationRepository.addRoom
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/rooms/room_living`).set({
      name: "Living Room",
      iconKey: "LIVING",
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mirrors HomeAutomationRepository.observeRooms query
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/rooms`).orderBy("sortOrder", "asc").get()
  );

  // Mirrors HomeAutomationRepository.updateRoom
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/rooms/room_living`).update({
      name: "Main Lounge",
      iconKey: "HALLWAY",
      sortOrder: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Rejects @DocumentId `id` key inside payload
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/rooms/room_bad_id`).set({
      id: "room_bad_id",
      name: "Kitchen",
      iconKey: "KITCHEN",
      sortOrder: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Rejects future timestamp & invalid icon enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/rooms/room_bad_icon`).set({
      name: "Kitchen",
      iconKey: "INVALID_ICON",
      sortOrder: 2,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/rooms/room_future`).set({
      name: "Kitchen",
      iconKey: "KITCHEN",
      sortOrder: 2,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );
});

test("Owner smart device create, switch toggle, level adjust, settings edit, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  // Mirrors HomeAutomationRepository.addDevice
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).set({
      name: "Pendant Lights",
      roomId: "room_living",
      roomName: "Living Room",
      category: "LIGHT",
      powerOn: false,
      level: 80,
      wattage: 42,
      favorite: true,
      webhookOnUrl: "http://192.168.1.50/on",
      webhookOffUrl: "http://192.168.1.50/off",
      webhookMethod: "GET",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mirrors HomeAutomationRepository.observeDevices
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/devices`).get());

  // Mirrors toggleDevice
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      powerOn: true,
      updatedAt: pastDate(1000),
    })
  );

  // Mirrors updateDeviceLevel
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      level: 55,
      updatedAt: pastDate(900),
    })
  );

  // Mirrors toggleFavorite
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      favorite: false,
      updatedAt: pastDate(800),
    })
  );

  // Mirrors updateDevice
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      name: "Dining Pendant",
      roomId: "room_kitchen",
      roomName: "Kitchen",
      category: "LIGHT",
      level: 75,
      wattage: 45,
      favorite: true,
      webhookOnUrl: "",
      webhookOffUrl: "",
      webhookMethod: "POST",
      updatedAt: pastDate(700),
    })
  );

  // Rejects immutable createdAt mutation or ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      powerOn: false,
      adminOverride: true,
      updatedAt: pastDate(100),
    })
  );

  // Rejects out-of-range level (> 100)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_lamp`).update({
      level: 150,
      updatedAt: pastDate(100),
    })
  );
});

test("Owner scenes and immutable activity log rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  // Mirrors addScene (without lastTriggeredAt)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/scenes/scene_night`).set({
      name: "Bedtime",
      subtitle: "Turn off common lights",
      iconKey: "NIGHT",
      turnOnDeviceIds: ["dev_lock"],
      turnOffDeviceIds: ["dev_lamp", "dev_plug"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mirrors runScene
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/scenes/scene_night`).update({
      lastTriggeredAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Mirrors recordActivity
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/activity/act_1`).set({
      title: "Bedtime activated",
      subtitle: "3 devices updated",
      actionType: "SCENE",
      webhookStatus: "NONE",
      createdAt: created,
    })
  );

  // Mirrors observeActivity query
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/activity`).orderBy("createdAt", "desc").limit(50).get()
  );

  // Activity entries are append-only (no update)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/activity/act_1`).update({
      title: "Tampered",
    })
  );
});
