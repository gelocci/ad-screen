package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.screen.entity.WallShape;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.WallRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
@Transactional
public class WallService {

    private final WallRepository wallRepository;
    private final ScreenRepository screenRepository;

    public WallService(WallRepository wallRepository, ScreenRepository screenRepository) {
        this.wallRepository = wallRepository;
        this.screenRepository = screenRepository;
    }

    /** A primeira TV da lista empresta a programação dela. As outras guardam a sua para quando o painel acabar. */
    public Wall create(Organization organization, String name, WallShape shape, List<UUID> screenIds,
                       String infoText, String infoLink) {
        if (screenIds == null || new HashSet<>(screenIds).size() != screenIds.size()
                || screenIds.size() != shape.getSize()) {
            throw new IllegalArgumentException("Marque " + shape.getSize() + " TVs para esse painel.");
        }
        List<UUID> free = availableFor(organization.getId()).stream().map(Screen::getId).toList();
        if (!free.containsAll(screenIds)) {
            throw new IllegalArgumentException("Uma dessas TVs não está livre. Confira a lista e tente de novo.");
        }
        Wall wall = wallRepository.save(Wall.create(organization, screenIds.getFirst(), name, shape, infoText, infoLink));
        for (int i = 0; i < screenIds.size(); i++) {
            screenRepository.findById(screenIds.get(i)).orElseThrow().joinWall(wall, i);
        }
        return wall;
    }

    /** numbers: o número que apareceu em cada TV, na ordem da parede. */
    public void assemble(UUID wallId, List<Integer> numbers) {
        Wall wall = find(wallId);
        List<Screen> screens = screensOf(wallId);
        if (numbers == null || numbers.size() != screens.size()
                || !numbers.stream().sorted().toList().equals(screens.stream().map(Screen::getWallNumber).toList())) {
            throw new IllegalArgumentException("Toque em todos os números, um para cada TV.");
        }
        for (int i = 0; i < numbers.size(); i++) {
            screens.get(numbers.get(i) - 1).joinWall(wall, i);
        }
        wall.assembled();
    }

    public void reassemble(UUID wallId) { find(wallId).reassemble(); }

    public void configure(UUID wallId, String name, int gap, boolean turnedLeft, String infoText, String infoLink) {
        find(wallId).configure(name, gap, turnedLeft, infoText, infoLink);
    }

    /** Cada TV volta à própria programação. */
    public void dissolve(UUID wallId) {
        screensOf(wallId).forEach(Screen::leaveWall);
        screenRepository.flush();
        wallRepository.deleteById(wallId);
    }

    @Transactional(readOnly = true)
    public Wall find(UUID id) {
        return wallRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Painel não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<Wall> findByOrganization(UUID organizationId) {
        return wallRepository.findByOrganization_IdOrderByName(organizationId);
    }

    /** Na ordem da parede. */
    @Transactional(readOnly = true)
    public List<Screen> screensOf(UUID wallId) {
        return screenRepository.findByWall_IdOrderByWallPosition(wallId);
    }

    @Transactional(readOnly = true)
    public List<Screen> availableFor(UUID organizationId) {
        return screenRepository.findByOrganization_IdAndStatus(organizationId, ScreenStatus.ACTIVE).stream()
                .filter(s -> s.getWall() == null && !s.isAwaitingDevice()) // montar pede as TVs ligadas
                .sorted(Comparator.comparing(Screen::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** A TV que manda na programação: ela mesma ou, no painel, a que emprestou a dela. */
    @Transactional(readOnly = true)
    public Screen leadOf(Screen screen) {
        return screen.isFollower()
                ? screenRepository.findById(screen.getWall().getLeadScreenId()).orElse(screen) : screen;
    }
}
